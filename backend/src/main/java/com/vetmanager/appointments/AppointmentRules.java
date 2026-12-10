package com.vetmanager.appointments;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import com.vetmanager.appointments.AppointmentDtos.Status;
import com.vetmanager.appointments.AppointmentDtos.Window;
import org.springframework.http.HttpStatus;

final class AppointmentRules {
    private AppointmentRules() {}

    static Instant resolve(LocalDate date, LocalTime time, ZoneId zone) {
        if (date.getYear() < 1000 || date.getYear() > 9998 || time.getSecond() != 0 || time.getNano() != 0) {
            throw AgendaError.invalid("Usa una fecha válida y una hora con precisión de minutos.");
        }
        LocalDateTime local = date.atTime(time);
        var offsets = zone.getRules().getValidOffsets(local);
        if (offsets.size() != 1) {
            throw AgendaError.invalid("La hora local es ambigua o inexistente en la zona de la clínica.");
        }
        return local.toInstant(offsets.getFirst());
    }

    static boolean covers(Period period, List<Window> windows, ZoneId zone) {
        var start = period.start.atZone(zone);
        var end = period.end.atZone(zone);
        if (!start.toLocalDate().equals(end.toLocalDate()) || !end.toLocalTime().isAfter(start.toLocalTime())) return false;
        return windows.stream().anyMatch(window -> window.day() == start.getDayOfWeek().getValue()
                && !start.toLocalTime().isBefore(window.start()) && !end.toLocalTime().isAfter(window.end()));
    }

    static boolean overlaps(Period left, Period right) {
        return left.start.isBefore(right.end) && left.end.isAfter(right.start);
    }

    static Period slot(Instant start, int minutes) {
        return new Period(start, start.plus(Duration.ofMinutes(minutes)));
    }

    static boolean reschedulable(Status current) {
        return current == Status.PENDING || current == Status.CONFIRMED;
    }

    static void transition(Status current, Status next, Instant starts, Instant now, String reason) {
        Set<Status> allowed = switch (current) {
            case PENDING -> Set.of(Status.CONFIRMED, Status.CHECKED_IN, Status.CANCELLED, Status.NO_SHOW);
            case CONFIRMED -> Set.of(Status.CHECKED_IN, Status.CANCELLED, Status.NO_SHOW);
            case CHECKED_IN -> Set.of(Status.IN_PROGRESS, Status.CANCELLED);
            case IN_PROGRESS -> Set.of(Status.COMPLETED);
            default -> Set.of();
        };
        if (!allowed.contains(next)) throw AgendaError.conflict("TRANSICION_INVALIDA", "Ese cambio de estado no está permitido.");
        if ((next == Status.NO_SHOW || next == Status.IN_PROGRESS) && now.isBefore(starts)) {
            throw AgendaError.conflict("CITA_NO_INICIADA", "La hora de inicio de la cita aún no ha llegado.");
        }
        if (next == Status.CANCELLED && (reason == null || reason.isBlank())) {
            throw AgendaError.invalid("Indica el motivo de cancelación.");
        }
    }

    record Period(Instant start, Instant end) {}
}

final class AgendaError extends RuntimeException {
    final HttpStatus status;
    final String code;
    AgendaError(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
    static AgendaError invalid(String message) {
        return new AgendaError(HttpStatus.UNPROCESSABLE_ENTITY, "AGENDA_INVALIDA", message);
    }
    static AgendaError conflict(String code, String message) {
        return new AgendaError(HttpStatus.CONFLICT, code, message);
    }
    static AgendaError missing() {
        return new AgendaError(HttpStatus.NOT_FOUND, "CITA_NO_ENCONTRADA", "La cita no existe.");
    }
}
