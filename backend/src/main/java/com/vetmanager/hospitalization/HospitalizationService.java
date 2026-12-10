package com.vetmanager.hospitalization;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import com.vetmanager.hospitalization.HospitalizationDtos.*;
import com.vetmanager.security.AuthService.Identity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("mysql")
class HospitalizationService {
    private final HospitalizationRepository repository;
    private final ZoneId zone;
    HospitalizationService(HospitalizationRepository repository,@Value("${vet.agenda.zone}") String zone) {
        this.repository=repository;
        this.zone=ZoneId.of(zone);
    }

    @Transactional(readOnly=true)
    Context context(Identity actor) {
        return new Context(repository.kennels(),has(actor,"HOSPITALIZATION_WRITE")?repository.visits(id(actor)):List.of(),
                zone.getId(),LocalDate.now(zone));
    }

    @Transactional(readOnly=true)
    List<Summary> history(Identity actor,Long pet,State state,int page) {
        return repository.history(id(actor),pet,state,page,restricted(actor));
    }

    @Transactional(readOnly=true)
    Hospitalization detail(Identity actor,long id) {
        Summary patient=repository.summary(id,id(actor),restricted(actor));
        boolean active=patient.dischargedAt()==null;
        boolean manager=active && has(actor,"HOSPITALIZATION_WRITE") && repository.responsible(id,id(actor));
        boolean care=active && has(actor,"HOSPITALIZATION_CARE");
        return new Hospitalization(patient,manager,care,repository.stays(id),repository.monitoring(id),
                repository.feeding(id),repository.medication(id),
                care?repository.orders(Long.parseLong(patient.consultationId())):List.of(),repository.discharge(id).orElse(null));
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    void addKennel(Identity actor,KennelInput input) {
        try { repository.addKennel(id(actor),input); }
        catch(DataIntegrityViolationException ex) { throw conflict("El código de jaula ya existe."); }
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    void kennelStatus(Identity actor,long id,KennelStatus input) {
        repository.lockKennel(id);
        if (!input.active() && repository.kennel(id).occupied()) throw conflict("La jaula está ocupada.");
        repository.kennelStatus(id(actor),id,input.active());
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Hospitalization admit(Identity actor,Admission input) {
        var visit=repository.admissionVisit(input.consultationId(),id(actor));
        repository.lockKennel(input.kennelId());
        requireFree(input.kennelId());
        Instant now=Instant.now().truncatedTo(ChronoUnit.MICROS);
        long id;
        try { id=repository.admit(id(actor),input,visit,now); }
        catch(DataIntegrityViolationException ex) { throw conflict("El paciente ya está internado o la jaula acaba de ocuparse."); }
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Hospitalization transfer(Identity actor,long id,Transfer input) {
        Summary patient=active(actor,id);
        requireManager(actor,id);
        long previous=Long.parseLong(patient.kennelId());
        if (previous==input.kennelId()) throw conflict("El paciente ya está en esa jaula.");
        repository.lockKennel(Math.min(previous,input.kennelId()));
        repository.lockKennel(Math.max(previous,input.kennelId()));
        requireFree(input.kennelId());
        Instant now=Instant.now().truncatedTo(ChronoUnit.MICROS);
        repository.endStay(id,now);
        try { repository.stay(id(actor),id,input.kennelId(),now); }
        catch(DataIntegrityViolationException ex) { throw conflict("La jaula acaba de ocuparse. Se conserva la estancia anterior."); }
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Hospitalization monitor(Identity actor,long id,Monitoring input) {
        Summary patient=active(actor,id);
        occurredAt(patient,input.occurredAt());
        repository.monitor(id(actor),id,input,Long.parseLong(patient.petId()));
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Hospitalization feed(Identity actor,long id,Feeding input) {
        Summary patient=active(actor,id);
        occurredAt(patient,input.occurredAt());
        repository.feed(id(actor),id,input);
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Hospitalization medicate(Identity actor,long id,Medication input) {
        Summary patient=active(actor,id);
        occurredAt(patient,input.occurredAt());
        Order order=repository.lockOrder(Long.parseLong(patient.consultationId()),input.prescriptionItemId());
        if (order.dose().compareTo(input.dose())!=0 && (input.notes()==null || input.notes().isBlank())) {
            throw new HospitalizationError(422,"Explica la diferencia entre dosis administrada y dosis prescrita.");
        }
        repository.medication(id(actor),id,input,order);
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Hospitalization discharge(Identity actor,long id,Discharge input) {
        Summary patient=active(actor,id);
        requireManager(actor,id);
        if (input.followUpDate()!=null && (input.followUpDate().isBefore(LocalDate.now(zone)) || input.followUpDate().getYear()>9998)) {
            throw new HospitalizationError(422,"La fecha de seguimiento debe ser de hoy o posterior.");
        }
        Instant now=Instant.now().truncatedTo(ChronoUnit.MICROS);
        repository.discharge(id(actor),id,repository.veterinarian(id),now,input);
        return detail(actor,id);
    }

    private Summary active(Identity actor,long id) {
        repository.summary(id,id(actor),restricted(actor));
        repository.lockHospitalization(id);
        Summary patient=repository.summary(id,id(actor),restricted(actor));
        if (patient.dischargedAt()!=null) throw conflict("La hospitalización ya tiene alta.");
        return patient;
    }

    private void requireManager(Identity actor,long id) {
        if (!repository.responsible(id,id(actor))) throw new HospitalizationError(403,"Solo el veterinario responsable puede gestionar este internamiento.");
    }

    private void requireFree(long id) {
        Kennel kennel=repository.kennel(id);
        if (!kennel.active() || kennel.occupied()) throw conflict("La jaula no está disponible.");
    }

    private static void occurredAt(Summary patient,Instant time) {
        if (time.isBefore(patient.admittedAt())) throw new HospitalizationError(422,"El seguimiento no puede ser anterior al ingreso.");
    }
    private static long id(Identity actor) { return Long.parseLong(actor.id()); }
    private static boolean has(Identity actor,String permission) { return actor.permissions().contains(permission); }
    private static boolean restricted(Identity actor) {
        return has(actor,"HOSPITALIZATION_CARE")&&!has(actor,"HOSPITALIZATION_WRITE");
    }
    private static HospitalizationError conflict(String message) { return new HospitalizationError(409,message); }
}
