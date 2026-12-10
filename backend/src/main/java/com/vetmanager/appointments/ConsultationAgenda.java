package com.vetmanager.appointments;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("mysql")
public class ConsultationAgenda {
    private final AppointmentQueries queries;
    private final AppointmentService service;

    ConsultationAgenda(AppointmentQueries queries, AppointmentService service) {
        this.queries = queries;
        this.service = service;
    }

    public void start(long actor, long id, long pet, long vet) {
        try {
            if (queries.vetOf(id) != vet || !queries.lockVet(vet)) throw new Conflict("La cita no corresponde al profesional.");
            var row = queries.row(id);
            if (!row.petId().equals(Long.toString(pet)) || !row.vetId().equals(Long.toString(vet))) {
                throw new Conflict("La cita no corresponde al paciente y profesional seleccionados.");
            }
            if (!row.status().equals(AppointmentDtos.Status.IN_PROGRESS)) {
                service.status(actor, id, new AppointmentDtos.Transition(AppointmentDtos.Status.IN_PROGRESS, "Inicio de consulta"));
            }
        } catch (AgendaError error) {
            throw new Conflict(error.getMessage());
        }
    }

    public void lockForClosing(long appointment, long vet) {
        try {
            queries.lockVet(vet);
            if (queries.vetOf(appointment) != vet) throw new Conflict("La cita cambió de profesional.");
        } catch (AgendaError error) {
            throw new Conflict(error.getMessage());
        }
    }

    public void finish(long actor, long id) {
        try {
            service.status(actor, id, new AppointmentDtos.Transition(AppointmentDtos.Status.COMPLETED, "Cierre de consulta"));
        } catch (AgendaError error) {
            throw new Conflict(error.getMessage());
        }
    }

    public static final class Conflict extends RuntimeException {
        Conflict(String message) { super(message); }
    }
}
