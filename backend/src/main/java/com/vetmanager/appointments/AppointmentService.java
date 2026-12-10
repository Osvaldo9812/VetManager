package com.vetmanager.appointments;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.vetmanager.appointments.AppointmentDtos.*;
import com.vetmanager.appointments.AppointmentRules.Period;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("mysql")
class AppointmentService {
    private final AppointmentRepository appointments;
    private final AppointmentQueries queries;

    AppointmentService(AppointmentRepository appointments, AppointmentQueries queries) {
        this.appointments = appointments;
        this.queries = queries;
    }

    @Transactional(readOnly = true)
    Calendar calendar(LocalDate from, LocalDate until, Long vet) {
        long days = java.time.temporal.ChronoUnit.DAYS.between(from, until);
        if (days < 1 || days > 42 || from.getYear() < 1000 || until.getYear() > 9998) {
            throw AgendaError.invalid("El rango de calendario debe ser de 1 a 42 días.");
        }
        return new Calendar(queries.zone().getId(), LocalDate.now(queries.zone()), queries.list(
                from.atStartOfDay(queries.zone()).toInstant(), until.atStartOfDay(queries.zone()).toInstant(), vet));
    }

    @Transactional(readOnly = true)
    Calendar upcoming(Long vet) {
        return new Calendar(queries.zone().getId(), LocalDate.now(queries.zone()), queries.upcoming(Instant.now(), vet));
    }

    @Transactional(readOnly = true)
    Detail get(long id) {
        return new Detail(queries.row(id), queries.history(id));
    }

    @Transactional(readOnly = true)
    Availability availability(long vet, LocalDate date, int minutes, Long exclude) {
        if (date.getYear() < 1000 || date.getYear() > 9998) throw AgendaError.invalid("Usa una fecha válida.");
        if (!queries.vets().stream().anyMatch(option -> option.id().equals(Long.toString(vet)))) {
            throw AgendaError.invalid("Selecciona un veterinario activo.");
        }
        Instant from = date.atStartOfDay(queries.zone()).toInstant();
        Instant until = date.plusDays(1).atStartOfDay(queries.zone()).toInstant();
        var windows = queries.windows(vet);
        var blocked = queries.blocked(vet, from, until);
        var occupied = queries.occupied(vet, from, until, exclude);
        Instant now = Instant.now();
        var slots = new ArrayList<LocalTime>();
        for (int minute = 0; minute < 1440; minute += 15) {
            LocalTime time = LocalTime.of(minute / 60, minute % 60);
            if (queries.zone().getRules().getValidOffsets(date.atTime(time)).size() != 1) continue;
            Period slot = AppointmentRules.slot(AppointmentRules.resolve(date, time, queries.zone()), minutes);
            if (!slot.start().isBefore(now) && AppointmentRules.covers(slot, windows, queries.zone())
                    && clear(slot, blocked) && clear(slot, occupied)) {
                slots.add(time);
            }
        }
        return new Availability(queries.zone().getId(), slots);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Row create(long actor, Create input) {
        requireActiveVet(input.slot().vetId());
        long owner = queries.lockPatient(input.petId());
        if (owner != input.ownerId()) throw AgendaError.invalid("La mascota no pertenece al responsable seleccionado.");
        Period period = validate(input.slot(), null);
        var appointment = new Appointment();
        appointment.petId = input.petId();
        appointment.ownerId = owner;
        appointment.createdBy = actor;
        appointment.updatedBy = actor;
        appointment.reason = input.reason().strip();
        appointment.status = Status.PENDING.name();
        schedule(appointment, input.slot().vetId(), period);
        appointments.saveAndFlush(appointment);
        queries.event(appointment.id, actor, "CREATED", null, snapshot(appointment), null);
        return queries.row(appointment.id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Row reschedule(long actor, long id, Reschedule input) {
        long oldVet = queries.vetOf(id), newVet = input.slot().vetId();
        boolean firstActive = queries.lockVet(Math.min(oldVet, newVet));
        boolean secondActive = oldVet == newVet ? firstActive : queries.lockVet(Math.max(oldVet, newVet));
        if (!(newVet <= oldVet ? firstActive : secondActive)) throw AgendaError.invalid("Selecciona un veterinario activo.");
        Appointment appointment = locked(id, oldVet);
        if (!AppointmentRules.reschedulable(Status.valueOf(appointment.status))) {
            throw AgendaError.conflict("CITA_NO_REPROGRAMABLE", "Solo se pueden reprogramar citas pendientes o confirmadas.");
        }
        long owner = queries.lockPatient(appointment.petId);
        Period period = validate(input.slot(), id);
        Snapshot before = snapshot(appointment);
        schedule(appointment, newVet, period);
        appointment.ownerId = owner;
        appointment.updatedBy = actor;
        appointments.flush();
        queries.event(id, actor, "RESCHEDULED", before, snapshot(appointment), input.reason().strip());
        return queries.row(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Row status(long actor, long id, Transition input) {
        long vet = queries.vetOf(id);
        queries.lockVet(vet);
        Appointment appointment = locked(id, vet);
        Status previous = Status.valueOf(appointment.status);
        AppointmentRules.transition(previous, input.status(), appointment.start.toInstant(ZoneOffset.UTC),
                Instant.now(), input.reason());
        if (input.status() == Status.CANCELLED && previous == Status.CHECKED_IN && queries.hasConsultation(id)) {
            throw AgendaError.conflict("ATENCION_INICIADA", "La atención ya comenzó. Gestiona primero la consulta vinculada.");
        }
        if (input.status() == Status.COMPLETED && queries.hasOpenConsultation(id)) {
            throw AgendaError.conflict("CONSULTA_ABIERTA", "Cierra la consulta vinculada antes de completar la cita.");
        }
        Snapshot before = snapshot(appointment);
        appointment.status = input.status().name();
        appointment.updatedBy = actor;
        appointments.flush();
        queries.event(id, actor, "STATUS_CHANGED", before, snapshot(appointment),
                input.reason() == null || input.reason().isBlank() ? null : input.reason().strip());
        return queries.row(id);
    }

    @Transactional(readOnly = true)
    Schedule schedule(long user) {
        Option option = queries.eligibleUser(user)
                .orElseThrow(() -> AgendaError.invalid("Selecciona una cuenta veterinaria activa."));
        return queries.vetForUser(user).map(vet -> new Schedule(queries.zone().getId(), option, queries.windows(vet),
                queries.blocks(vet, Instant.now())))
                .orElseGet(() -> new Schedule(queries.zone().getId(), option, List.of(), List.of()));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Schedule configure(long actor, long user, ScheduleInput input) {
        long vet = queries.provision(user, actor);
        requireActiveVet(vet);
        var windows = input.windows().stream().sorted(Comparator.comparingInt(Window::day).thenComparing(Window::start)).toList();
        Window previous = null;
        for (Window window : windows) {
            if (!window.end().isAfter(window.start()) || !minute(window.start()) || !minute(window.end())
                    || (previous != null && previous.day() == window.day() && previous.end().isAfter(window.start()))) {
                throw AgendaError.invalid("Las franjas del mismo día deben ser válidas y no superponerse.");
            }
            previous = window;
        }
        Instant now = Instant.now();
        List<Period> blocks = input.blocks().stream().map(block -> {
            Period period = new Period(AppointmentRules.resolve(block.date(), block.start(), queries.zone()),
                    AppointmentRules.resolve(block.date(), block.end(), queries.zone()));
            if (!period.end().isAfter(period.start()) || !period.end().isAfter(now)) {
                throw AgendaError.invalid("Los bloqueos deben terminar en el futuro y después de su inicio.");
            }
            return period;
        }).toList();
        for (Period appointment : queries.future(vet, now)) {
            if (!AppointmentRules.covers(appointment, windows, queries.zone()) || !clear(appointment, blocks)) {
                throw AgendaError.conflict("HORARIO_CON_RESERVAS", "Reprograma o cancela las citas afectadas antes de cambiar el horario.");
            }
        }
        queries.configure(vet, actor, windows, input.blocks(), blocks, now);
        return schedule(user);
    }

    private Period validate(SlotInput input, Long excluded) {
        Period period = AppointmentRules.slot(AppointmentRules.resolve(input.date(), input.time(), queries.zone()), input.duration());
        if (period.start().isBefore(Instant.now())) throw AgendaError.invalid("La reserva debe comenzar en el futuro.");
        long vet = input.vetId();
        if (!AppointmentRules.covers(period, queries.windows(vet), queries.zone())
                || !clear(period, queries.blocked(vet, period.start(), period.end()))) {
            throw AgendaError.conflict("FUERA_DE_DISPONIBILIDAD", "La franja está fuera del horario del veterinario o tiene un bloqueo.");
        }
        if (!clear(period, queries.occupied(vet, period.start(), period.end(), excluded))) {
            throw AgendaError.conflict("CITA_SOLAPADA", "El veterinario ya tiene una cita en esa franja.");
        }
        return period;
    }

    private Appointment locked(long id, long expectedVet) {
        Appointment appointment = appointments.lockById(id).orElseThrow(AgendaError::missing);
        if (appointment.vetId != expectedVet) {
            throw AgendaError.conflict("CITA_MODIFICADA", "La cita cambió de veterinario. Recarga antes de volver a intentar.");
        }
        return appointment;
    }

    private void requireActiveVet(long vet) {
        if (!queries.lockVet(vet)) throw AgendaError.invalid("Selecciona un veterinario activo.");
    }

    private static boolean minute(LocalTime time) {
        return time.getSecond() == 0 && time.getNano() == 0;
    }

    private static boolean clear(Period period, List<Period> conflicts) {
        return conflicts.stream().noneMatch(conflict -> AppointmentRules.overlaps(period, conflict));
    }

    private static void schedule(Appointment appointment, long vet, Period period) {
        appointment.vetId = vet;
        appointment.start = AppointmentQueries.utc(period.start());
        appointment.end = AppointmentQueries.utc(period.end());
    }

    private static Snapshot snapshot(Appointment appointment) {
        return new Snapshot(appointment.vetId.toString(), appointment.start.toInstant(ZoneOffset.UTC),
                appointment.end.toInstant(ZoneOffset.UTC), Status.valueOf(appointment.status));
    }
}
