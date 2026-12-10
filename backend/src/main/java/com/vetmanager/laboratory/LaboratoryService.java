package com.vetmanager.laboratory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import com.vetmanager.common.files.ClinicalDocuments;
import com.vetmanager.laboratory.LaboratoryDtos.*;
import com.vetmanager.security.AuthService.Identity;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Profile("mysql")
class LaboratoryService {
    private final LaboratoryRepository repository;
    LaboratoryService(LaboratoryRepository repository){this.repository=repository;}

    @Transactional(readOnly=true)
    Context context(Identity actor){
        boolean requester=has(actor,"LAB_REQUEST")&&repository.doctor(id(actor),false).isPresent();
        return new Context(repository.studies(),repository.tests(null),repository.options(CatalogKind.LABORATORY),
                repository.options(CatalogKind.METHOD),repository.options(CatalogKind.SAMPLE_TYPE),repository.species(),
                repository.references(),requester?repository.staff():List.of(),requester?repository.visits(id(actor)):List.of());
    }
    @Transactional
    void catalog(Identity actor,CatalogKind kind,NameInput input){
        try{repository.catalog(id(actor),kind,input);}catch(DataIntegrityViolationException ex){throw conflict("El nombre ya existe.");}
    }
    @Transactional
    void study(Identity actor,StudyInput input){
        try{repository.study(id(actor),input);}catch(DataIntegrityViolationException ex){throw new LaboratoryError(422,"Revisa el código y el tipo de muestra del estudio.");}
    }
    @Transactional
    void test(Identity actor,TestInput input){
        try{repository.test(id(actor),input);}catch(DataIntegrityViolationException ex){throw conflict("El código de prueba ya existe en el estudio.");}
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    void reference(Identity actor,ReferenceInput input){
        if(input.lower()!=null&&input.upper()!=null&&input.lower().compareTo(input.upper())>0)
            throw new LaboratoryError(422,"El límite inferior debe ser menor o igual al superior.");
        if(input.lower()==null&&input.upper()==null&&(input.text()==null||input.text().isBlank()))
            throw new LaboratoryError(422,"Indica límites o una referencia textual.");
        repository.lockTest(input.testId());
        int current=repository.reference(input.testId(),input.speciesId(),input.methodId(),input.laboratoryId()).map(Reference::version).orElse(0);
        if(current!=input.expectedVersion())throw conflict("La referencia cambió. Recarga el catálogo.");
        try{repository.reference(id(actor),input);}
        catch(DataIntegrityViolationException ex){throw new LaboratoryError(422,"Revisa la especie, el método y el laboratorio.");}
    }
    @Transactional(readOnly=true)
    List<Summary> history(Identity actor,Long pet,State state,int page){return repository.history(id(actor),pet,state,page);}

    @Transactional(readOnly=true)
    Detail detail(Identity actor,long id){
        Summary order=repository.summary(id,id(actor));
        var root=repository.root(id);
        var results=repository.results(id);
        boolean process=processor(actor,root)&&order.patientActive()&&order.state()!=State.CANCELLED;
        boolean cancel=order.patientActive()&&order.state()!=State.CANCELLED&&order.state()!=State.COMPLETED
                &&(process||(has(actor,"LAB_REQUEST")&&root.owner()==id(actor)));
        boolean review=order.patientActive()&&order.state()==State.COMPLETED&&has(actor,"LAB_REVIEW")
                &&repository.doctor(id(actor),false).isPresent()&&repository.clinicalAccess(id,id(actor))
                &&!results.isEmpty()&&results.getFirst().review()==null;
        boolean attach=order.patientActive()&&order.state()!=State.CANCELLED&&(process||(has(actor,"LAB_REQUEST")&&root.owner()==id(actor)));
        return new Detail(order,process,cancel,review,attach,repository.requestedTests(id),repository.samples(id),
                results,repository.documents(id),repository.events(id));
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Detail request(Identity actor,OrderInput input){
        long vet=repository.doctor(id(actor),true).orElseThrow(()->new LaboratoryError(403,"Se requiere un veterinario activo."));
        var patient=repository.patient(input.consultationId(),vet);
        repository.lockStudy(input.studyId());
        List<Test> tests=repository.tests(input.studyId());
        if(tests.isEmpty()||tests.size()>100)throw new LaboratoryError(422,"El estudio debe tener entre 1 y 100 pruebas.");
        long assigned=input.assignedTo()==null?id(actor):input.assignedTo();
        if(repository.staff().stream().noneMatch(person->person.id().equals(Long.toString(assigned))))
            throw new LaboratoryError(422,"Selecciona personal activo con permiso de procesamiento.");
        long id;
        try{id=repository.create(id(actor),input,patient,assigned,tests);}
        catch(DataIntegrityViolationException ex){throw new LaboratoryError(422,"Selecciona método y laboratorio válidos.");}
        repository.event(id(actor),id,"REQUESTED","Solicitud registrada.");
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Detail sample(Identity actor,long id,SampleInput input){
        Summary order=locked(actor,id);process(actor,id);
        if(order.state()!=State.REQUESTED&&order.state()!=State.COLLECTED)throw conflict("Las muestras se registran antes de procesar.");
        if(!order.sampleTypeId().equals(Long.toString(input.sampleTypeId())))throw new LaboratoryError(422,"El tipo de muestra no corresponde al estudio.");
        if(input.collectedAt().isBefore(order.requestedAt()))throw new LaboratoryError(422,"La recolección no puede ser anterior a la solicitud.");
        try{repository.sample(id(actor),id,input);}catch(DataIntegrityViolationException ex){throw conflict("El código de muestra ya está registrado.");}
        repository.state(id,State.COLLECTED);
        repository.event(id(actor),id,"SAMPLE_COLLECTED","Muestra "+input.code().strip()+" registrada.");
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Detail transition(Identity actor,long id,Transition input){
        Summary order=locked(actor,id);
        com.vetmanager.common.validation.BusinessRules.version(order.version(),input.version(),()->conflict("La solicitud cambió. Vuelve a abrirla."));
        if(input.state()==State.CANCELLED){
            var root=repository.root(id);
            if(!processor(actor,root)&&!(has(actor,"LAB_REQUEST")&&root.owner()==id(actor)))
                throw new LaboratoryError(403,"No tienes autorización para cancelar.");
            if(order.state()==State.COMPLETED||order.state()==State.CANCELLED)throw conflict("La solicitud tiene un estado terminal.");
            if(input.reason()==null||input.reason().isBlank())throw new LaboratoryError(422,"Indica el motivo de cancelación.");
        }else{
            process(actor,id);
            if(input.state()==State.PROCESSING){
                if(order.state()!=State.COLLECTED||repository.samples(id).isEmpty())throw conflict("Registra la recolección antes de procesar.");
            }else if(input.state()==State.COMPLETED){
                if(order.state()!=State.PROCESSING||repository.latestVersion(id)==0)throw conflict("Registra los resultados antes de completar.");
            }else throw conflict("La transición no está permitida.");
        }
        repository.state(id,input.state());
        repository.event(id(actor),id,"STATUS_CHANGED",label(order.state())+" → "+label(input.state())
                +(input.reason()==null?"":" · "+input.reason().strip()));
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Detail result(Identity actor,long id,ResultInput input){
        Summary order=locked(actor,id);process(actor,id);
        if(order.state()!=State.PROCESSING&&order.state()!=State.COMPLETED)throw conflict("La solicitud debe estar en procesamiento o completada.");
        int latest=repository.latestVersion(id);
        if(latest!=input.expectedVersion())throw conflict("Hay una versión más reciente de resultados.");
        if(latest>0&&(input.correctionReason()==null||input.correctionReason().isBlank()))throw new LaboratoryError(422,"Explica la corrección de resultados.");
        Instant collected=repository.samples(id).stream().map(Sample::collectedAt).max(Instant::compareTo).orElseThrow();
        if(input.observedAt().isBefore(collected))throw new LaboratoryError(422,"Los resultados no pueden ser anteriores a la recolección.");
        var root=repository.root(id);
        var tests=repository.requestedTests(id);
        if(input.values().size()!=tests.size())throw new LaboratoryError(422,"Registra un resultado para cada prueba solicitada.");
        var seen=new HashSet<Long>();
        var values=new ArrayList<Value>();
        for(ValueInput value:input.values()){
            Test test=tests.stream().filter(item->item.id().equals(Long.toString(value.testId()))).findFirst()
                    .orElseThrow(()->new LaboratoryError(422,"La prueba no pertenece a esta solicitud."));
            if(!seen.add(value.testId()))throw new LaboratoryError(422,"No repitas pruebas en los resultados.");
            Reference reference=repository.reference(value.testId(),root.species(),root.method(),root.laboratory()).orElse(null);
            if(reference!=null&&!reference.unit().isBlank()&&!reference.unit().equals(value.unit().strip()))
                throw new LaboratoryError(422,"La unidad debe coincidir con la referencia configurada para la prueba.");
            values.add(new Value(test.id(),test.name(),value.value().strip(),value.unit().strip(),reference));
        }
        repository.result(id(actor),id,input,values);
        repository.event(id(actor),id,"RESULT_RECORDED","Versión "+(latest+1)
                +(input.correctionReason()==null?"":" · "+input.correctionReason().strip()));
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Detail review(Identity actor,long id,ReviewInput input){
        Summary order=locked(actor,id);
        if(!has(actor,"LAB_REVIEW")||!repository.clinicalAccess(id,id(actor)))throw new LaboratoryError(403,"La revisión requiere autorización clínica.");
        long vet=repository.doctor(id(actor),false).orElseThrow(()->new LaboratoryError(403,"Se requiere un veterinario activo."));
        if(order.state()!=State.COMPLETED)throw conflict("Completa el procesamiento antes de la revisión.");
        var results=repository.results(id);
        if(results.isEmpty()||results.getFirst().version()!=input.resultVersion())throw conflict("Selecciona la versión vigente para revisar.");
        Result result=results.getFirst();
        if(result.review()!=null)throw conflict("Esta versión ya tiene una revisión registrada.");
        repository.review(id(actor),Long.parseLong(result.id()),vet,input);
        repository.event(id(actor),id,"REVIEWED","Versión "+result.version()+" · "
                +(input.decision()==ReviewDecision.ACCEPTED?"Validada por veterinario":"Requiere corrección de informe"));
        return detail(actor,id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Detail attach(Identity actor,long id,String name,byte[] bytes){
        Summary order=locked(actor,id);
        var root=repository.root(id);
        if(!processor(actor,root)&&!(has(actor,"LAB_REQUEST")&&root.owner()==id(actor)))throw new LaboratoryError(403,"No tienes permiso para adjuntar.");
        if(order.state()==State.CANCELLED)throw conflict("La solicitud cancelada es de solo lectura.");
        ClinicalDocuments.CheckedFile file;
        try{file=ClinicalDocuments.validate(name,bytes);}catch(ClinicalDocuments.InvalidFile error){throw new LaboratoryError(error.status,error.getMessage());}
        repository.document(id(actor),id,file.name(),file.type(),file.bytes());
        repository.event(id(actor),id,"DOCUMENT_ADDED",file.name());
        return detail(actor,id);
    }

    @Transactional(readOnly=true)
    Download download(Identity actor,long id,long document){repository.summary(id,id(actor));return repository.download(id,document);}

    private Summary locked(Identity actor,long id){
        repository.summary(id,id(actor));repository.lock(id);Summary order=repository.summary(id,id(actor));
        if(!order.patientActive())throw conflict("El paciente archivado conserva los estudios en modo lectura.");
        return order;
    }
    private void process(Identity actor,long id){
        if(!processor(actor,repository.root(id)))throw new LaboratoryError(403,"Solo el personal asignado o el solicitante autorizado puede procesar.");
    }
    private static boolean processor(Identity actor,LaboratoryRepository.Root root){
        return has(actor,"LAB_PROCESS")&&(root.assigned()==id(actor)||root.owner()==id(actor));
    }
    private static long id(Identity actor){return Long.parseLong(actor.id());}
    private static boolean has(Identity actor,String permission){return actor.permissions().contains(permission);}
    private static String label(State state){
        return switch(state){case REQUESTED->"Solicitado";case COLLECTED->"Recolectado";case PROCESSING->"Procesando";
            case COMPLETED->"Completado";case CANCELLED->"Cancelado";};
    }
    private static LaboratoryError conflict(String message){return new LaboratoryError(409,message);}
}
