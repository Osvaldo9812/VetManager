package com.vetmanager.surgery;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import com.vetmanager.common.files.ClinicalDocuments;
import com.vetmanager.security.AuthService.Identity;
import com.vetmanager.surgery.SurgeryDtos.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Profile("mysql")
class SurgeryService {
    private final SurgeryRepository repository;
    private final ZoneId zone;
    SurgeryService(SurgeryRepository repository,@Value("${vet.agenda.zone}")String zone){
        this.repository=repository;this.zone=ZoneId.of(zone);
    }

    @Transactional(readOnly=true)
    Context context(Identity actor){
        boolean writer=has(actor,"SURGERY_WRITE")&&repository.doctor(id(actor));
        return new Context(writer?repository.visits(id(actor)):List.of(),writer?repository.staff():List.of(),zone.getId(),LocalDate.now(zone));
    }

    @Transactional(readOnly=true)
    List<Summary> history(Identity actor,Long pet,State state,int page){return repository.history(id(actor),pet,state,page);}

    @Transactional(readOnly=true)
    SurgicalProcedure detail(Identity actor,long id){
        Summary row=repository.summary(id,id(actor));
        boolean doctor=has(actor,"SURGERY_WRITE")&&repository.doctor(id(actor))&&row.patientActive();
        return new SurgicalProcedure(row,doctor&&repository.owner(id,id(actor)),doctor,
                row.patientActive()&&row.startedAt()!=null&&has(actor,"SURGERY_CARE"),
                row.patientActive()&&row.state()!=State.CANCELLED&&has(actor,"SURGERY_CARE"),
                repository.team(id),repository.events(id),repository.attachments(id),repository.consents(id));
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    SurgicalProcedure plan(Identity actor,Plan input){
        long vet=repository.lockDoctor(id(actor));
        long pet=repository.lockVisit(input.consultationId(),vet);
        Instant end=end(input.startsAt(),input.duration());
        if(repository.overlaps(vet,input.startsAt(),end,null))throw conflict("El responsable ya tiene una cirugía en esa franja.");
        long id=repository.create(id(actor),vet,pet,input,end);
        repository.event(id(actor),id,"CREATED",now(),Map.of("procedure",input.procedure(),"schedule",new SurgerySchedule(input.startsAt(),end)));
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    SurgicalProcedure reschedule(Identity actor,long id,Reschedule input){
        long vet=repository.lockDoctor(id(actor));
        Summary row=locked(actor,id);
        manager(actor,id);version(row,input.version());
        if(row.state()!=State.SCHEDULED)throw conflict("Solo se reprograman cirugías programadas.");
        Instant end=end(input.startsAt(),input.duration());
        if(repository.overlaps(vet,input.startsAt(),end,id))throw conflict("El responsable ya tiene una cirugía en esa franja.");
        repository.schedule(id,input.startsAt(),end);
        repository.event(id(actor),id,"RESCHEDULED",now(),Map.of("before",row.schedule(),"after",
                new SurgerySchedule(input.startsAt(),end),"reason",input.reason().strip()));
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    SurgicalProcedure transition(Identity actor,long id,Transition input){
        Summary row=locked(actor,id);
        manager(actor,id);version(row,input.version());
        Instant now=now();
        switch(input.state()){
            case IN_PROGRESS->{
                if(row.state()!=State.SCHEDULED)throw conflict("La cirugía debe estar programada.");
                if(row.schedule().startsAt().isAfter(now))throw conflict("La hora programada aún no ha llegado.");
                if(!repository.latest(id,"PREOPERATIVE").map(data->data.path("cleared").asBoolean(false)).orElse(false)){
                    throw conflict("Registra una evaluación preoperatoria favorable antes de iniciar.");
                }
                if(!repository.hasConsent(id))throw conflict("Adjunta el consentimiento registrado antes de iniciar.");
            }
            case COMPLETED->{
                if(row.state()!=State.IN_PROGRESS)throw conflict("La cirugía debe estar en curso.");
                if(repository.latest(id,"REPORT").isEmpty())throw conflict("Se requiere el reporte quirúrgico para completar.");
            }
            case CANCELLED->{
                if(row.state()!=State.SCHEDULED&&row.state()!=State.IN_PROGRESS)throw conflict("La cirugía ya tiene un estado terminal.");
                if(input.reason()==null||input.reason().isBlank())throw new SurgeryError(422,"Indica el motivo de cancelación.");
            }
            default->throw conflict("La transición no está permitida.");
        }
        repository.state(id,input.state(),now);
        repository.event(id(actor),id,"STATUS_CHANGED",now,Map.of("from",row.state(),"to",input.state(),"reason",
                input.reason()==null?"":input.reason().strip()));
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    SurgicalProcedure assign(Identity actor,long id,Assign input){
        Summary row=locked(actor,id);manager(actor,id);version(row,input.version());
        if(input.userId()==id(actor)||repository.staff().stream().noneMatch(staff->staff.id().equals(Long.toString(input.userId())))){
            throw new SurgeryError(422,"Selecciona otro integrante clínico activo.");
        }
        try{repository.assign(id(actor),id,input);}
        catch(DataIntegrityViolationException ex){throw conflict("El integrante ya está asignado.");}
        repository.event(id(actor),id,"TEAM_ASSIGNED",now(),Map.of("userId",Long.toString(input.userId()),"role",input.role().strip()));
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    SurgicalProcedure revoke(Identity actor,long id,long member,Revoke input){
        Summary row=locked(actor,id);manager(actor,id);version(row,input.version());
        repository.revoke(id(actor),id,member);
        repository.event(id(actor),id,"TEAM_REVOKED",now(),Map.of("memberId",Long.toString(member),"reason",input.reason().strip()));
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    SurgicalProcedure preoperative(Identity actor,long id,PreoperativeAssessment input){
        Summary row=locked(actor,id);doctor(actor);
        if(row.state()!=State.SCHEDULED)throw conflict("La evaluación preoperatoria se registra antes de iniciar.");
        clinicalTime(row,input.occurredAt(),false);
        if(repository.latest(id,"PREOPERATIVE").isPresent()&&(input.reason()==null||input.reason().isBlank())){
            throw new SurgeryError(422,"Explica la actualización de la evaluación preoperatoria.");
        }
        repository.event(id(actor),id,"PREOPERATIVE",input.occurredAt(),input);
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    SurgicalProcedure anesthesia(Identity actor,long id,AnesthesiaRecord input){
        Summary row=locked(actor,id);doctor(actor);
        if(row.state()!=State.IN_PROGRESS)throw conflict("La anestesia se registra durante la cirugía.");
        clinicalTime(row,input.occurredAt(),true);
        repository.event(id(actor),id,"ANESTHESIA",input.occurredAt(),input);
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    SurgicalProcedure report(Identity actor,long id,SurgeryReport input){
        Summary row=locked(actor,id);doctor(actor);
        if(row.state()!=State.IN_PROGRESS&&row.state()!=State.COMPLETED)throw conflict("El reporte requiere una cirugía iniciada.");
        clinicalTime(row,input.occurredAt(),true);
        if(repository.latest(id,"REPORT").isPresent()&&(input.correctionReason()==null||input.correctionReason().isBlank())){
            throw new SurgeryError(422,"Indica el motivo de corrección del reporte.");
        }
        repository.event(id(actor),id,"REPORT",input.occurredAt(),input);
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    SurgicalProcedure postoperative(Identity actor,long id,PostoperativeRecord input){
        Summary row=locked(actor,id);
        clinicalTime(row,input.occurredAt(),true);
        repository.event(id(actor),id,"POSTOPERATIVE",input.occurredAt(),input);
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    SurgicalProcedure attach(Identity actor,long id,String category,String name,byte[] bytes,String signedBy,Instant signedAt){
        Summary row=locked(actor,id);
        if(row.state()==State.CANCELLED)throw conflict("La cirugía cancelada conserva sus documentos en modo lectura.");
        if(!category.equals("CONSENT")&&!category.equals("ATTACHMENT"))throw new SurgeryError(422,"Categoría de documento inválida.");
        if(category.equals("CONSENT")){
            if(row.state()!=State.SCHEDULED)throw conflict("El consentimiento se registra antes de iniciar.");
            if(signedBy==null||signedBy.isBlank()||signedBy.length()>160||signedAt==null){
                throw new SurgeryError(422,"Indica firmante y fecha del consentimiento.");
            }
            clinicalTime(row,signedAt,false);
        }else{signedBy=null;signedAt=null;}
        ClinicalDocuments.CheckedFile file;
        try{file=ClinicalDocuments.validate(name,bytes);}
        catch(ClinicalDocuments.InvalidFile error){throw new SurgeryError(error.status,error.getMessage());}
        long document=repository.attach(id(actor),id,category,file.name(),file.type(),file.bytes(),
                signedBy==null?null:signedBy.strip(),signedAt);
        repository.event(id(actor),id,"DOCUMENT_ADDED",now(),Map.of("documentId",Long.toString(document),"name",file.name(),"category",category));
        return detail(actor,id);
    }

    @Transactional(readOnly=true)
    Download download(Identity actor,long id,long document){
        repository.summary(id,id(actor));return repository.download(id,document);
    }

    private Summary locked(Identity actor,long id){
        repository.summary(id,id(actor));repository.lock(id);
        Summary row=repository.summary(id,id(actor));
        if(!row.patientActive())throw conflict("El paciente archivado conserva el episodio en modo lectura.");
        return row;
    }
    private void manager(Identity actor,long id){
        doctor(actor);
        if(!repository.owner(id,id(actor)))throw new SurgeryError(403,"Solo el responsable gestiona la programación, el equipo y el estado.");
    }
    private void doctor(Identity actor){
        if(!repository.doctor(id(actor)))throw new SurgeryError(403,"Se requiere un veterinario activo para documentar esta etapa.");
    }
    private static void version(Summary row,long expected){com.vetmanager.common.validation.BusinessRules.version(row.version(),expected,()->conflict("La cirugía cambió. Recárgala antes de guardar."));}
    private static void clinicalTime(Summary row,Instant time,boolean afterStart){
        if(time.isAfter(Instant.now())||time.atOffset(java.time.ZoneOffset.UTC).getYear()<1000)throw new SurgeryError(422,"Fecha clínica inválida.");
        if(afterStart&&(row.startedAt()==null||time.isBefore(row.startedAt())))throw new SurgeryError(422,"La anotación debe ser posterior al inicio.");
    }
    private static Instant end(Instant start,int duration){
        Instant end=start.plusSeconds(duration*60L);
        if(end.atOffset(java.time.ZoneOffset.UTC).getYear()>9998)throw new SurgeryError(422,"Usa una fecha válida.");
        return end;
    }
    private static Instant now(){return Instant.now().truncatedTo(ChronoUnit.MICROS);}
    private static long id(Identity actor){return Long.parseLong(actor.id());}
    private static boolean has(Identity actor,String permission){return actor.permissions().contains(permission);}
    private static SurgeryError conflict(String message){return new SurgeryError(409,message);}
}
