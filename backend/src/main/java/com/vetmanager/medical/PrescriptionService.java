package com.vetmanager.medical;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import com.vetmanager.medical.Prescription.*;
import com.vetmanager.security.AuthService.Identity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("mysql")
class PrescriptionService {
    private final PrescriptionRepository repository;
    private final PrescriptionPdf renderer;
    private final ZoneId zone;

    PrescriptionService(PrescriptionRepository repository,PrescriptionPdf renderer,@Value("${vet.agenda.zone}") String zone) {
        this.repository=repository;
        this.renderer=renderer;
        this.zone=ZoneId.of(zone);
    }

    @Transactional(readOnly=true)
    Context context(Identity actor) {
        boolean writer=actor.permissions().contains("PRESCRIPTION_WRITE");
        return new Context(repository.settings(false),repository.professional(id(actor),false).orElse(null),
                writer ? repository.visits(id(actor)) : List.of());
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    ClinicSettings settings(Identity actor,ClinicInput input) {
        if (repository.settings(true).version()!=input.version()) throw new MedicalError(409,"La configuración cambió. Recárgala antes de guardar.");
        try { repository.settings(id(actor),input); }
        catch (DataIntegrityViolationException ex) { throw new MedicalError(409,"La configuración fue creada por otra sesión."); }
        return repository.settings(false);
    }

    @Transactional
    Professional profile(Identity actor,Prescription.Profile input) {
        repository.professional(id(actor),true).orElseThrow(() -> new MedicalError(403,"Se requiere un perfil veterinario activo."));
        repository.profile(id(actor),input.registration());
        return repository.professional(id(actor),false).orElseThrow();
    }

    @Transactional(readOnly=true)
    List<Summary> history(Identity actor,Long pet,int page) { return repository.history(id(actor),pet,page); }

    @Transactional(readOnly=true)
    Prescription get(Identity actor,long prescription,Integer version) {
        var row=repository.version(prescription,version,id(actor));
        return new Prescription(Long.toString(prescription),Long.toString(row.consultation()),row.number(),row.issuedAt(),
                row.reason(),row.snapshot(),repository.treatment(row.rowId()),repository.items(row.rowId()));
    }

    record Pdf(String filename,byte[] bytes) {}
    @Transactional(readOnly=true)
    Pdf pdf(Identity actor,long prescription,Integer version) {
        var row=repository.version(prescription,version,id(actor));
        return new Pdf("receta-"+prescription+"-v"+row.number()+".pdf",repository.pdf(row.rowId()));
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Prescription issue(Identity actor,Issue input) {
        validate(input.content());
        Professional professional=professional(actor);
        var visit=repository.lockVisit(input.consultationId(),id(actor));
        Clinic clinic=clinic();
        long prescription=repository.create(id(actor),input.consultationId());
        return save(actor,prescription,input.consultationId(),1,null,input.content(),visit,professional,clinic);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Prescription correct(Identity actor,long prescription,Correction input) {
        repository.version(prescription,null,id(actor));
        validate(input.content());
        Professional professional=professional(actor);
        long consultation=repository.consultation(prescription);
        var visit=repository.lockVisit(consultation,id(actor));
        int latest=repository.lockLatest(prescription);
        com.vetmanager.common.validation.BusinessRules.version(latest,input.expectedVersion(),()->new MedicalError(409,"La receta tiene una versión más reciente. Vuelve a abrirla."));
        return save(actor,prescription,consultation,latest+1,input.reason().strip(),input.content(),visit,professional,clinic());
    }

    private Prescription save(Identity actor,long prescription,long consultation,int number,String reason,Content content,
                              PrescriptionRepository.VisitInfo visit,Professional professional,Clinic clinic) {
        Snapshot snapshot=new Snapshot(clinic,professional,Long.toString(visit.pet()),visit.patient(),visit.code(),
                visit.species(),visit.owner(),zone.getId());
        var result=new Prescription(Long.toString(prescription),Long.toString(consultation),number,Instant.now(),reason,
                snapshot,content.treatment(),content.items());
        repository.insertVersion(id(actor),visit.vet(),result,renderer.generate(result));
        return result;
    }

    private Professional professional(Identity actor) {
        var professional=repository.professional(id(actor),true)
                .orElseThrow(() -> new MedicalError(403,"Se requiere un perfil veterinario activo."));
        if (professional.registration()==null || professional.registration().isBlank()) {
            throw new MedicalError(422,"Completa tu registro profesional antes de emitir.");
        }
        return professional;
    }

    private Clinic clinic() {
        Clinic clinic=repository.settings(false).clinic();
        if (clinic==null) throw new MedicalError(422,"Configura los datos de la clínica antes de emitir.");
        return clinic;
    }

    private static void validate(Content content) {
        for (PrescriptionItem item:content.items()) {
            var schedule=item.schedule();
            if (schedule.endsOn()!=null && (schedule.startsOn()==null || schedule.endsOn().isBefore(schedule.startsOn()))) {
                throw new MedicalError(422,"El fin del tratamiento requiere inicio y debe ser igual o posterior.");
            }
            if ((schedule.startsOn()!=null && (schedule.startsOn().getYear()<1000 || schedule.startsOn().getYear()>9998))
                    || (schedule.endsOn()!=null && (schedule.endsOn().getYear()<1000 || schedule.endsOn().getYear()>9998))) {
                throw new MedicalError(422,"Usa fechas de tratamiento válidas.");
            }
        }
    }

    private static long id(Identity actor) { return Long.parseLong(actor.id()); }
}
