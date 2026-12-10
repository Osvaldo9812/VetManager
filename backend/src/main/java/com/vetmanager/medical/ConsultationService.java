package com.vetmanager.medical;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;

import com.vetmanager.appointments.ConsultationAgenda;
import com.vetmanager.medical.ConsultationDtos.*;
import com.vetmanager.security.AuthService.Identity;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("mysql")
class ConsultationService {
    private final ConsultationRepository repository;
    private final ConsultationAgenda agenda;

    ConsultationService(ConsultationRepository repository, ConsultationAgenda agenda) {
        this.repository = repository;
        this.agenda = agenda;
    }

    @Transactional(readOnly = true)
    Catalog catalog(Identity actor) {
        return new Catalog(repository.veterinarians(id(actor)), repository.diagnoses(), repository.vitals());
    }

    @Transactional(readOnly = true)
    List<Summary> history(Identity actor, Long pet, int page) {
        return repository.history(id(actor), assistant(actor), pet, page);
    }

    @Transactional(readOnly = true)
    Detail detail(Identity actor, long id) {
        var summary = repository.summary(id, id(actor), assistant(actor));
        var entity = repository.consultation(id, false);
        boolean limited = assistant(actor);
        boolean responsible = !limited && owns(actor, entity);
        boolean editable = entity.closedAt == null && (limited || responsible);
        return new Detail(summary, entity.version, editable, limited, entity.closedAt != null && responsible,
                limited ? null : entity.examination,
                limited ? null : entity.assessment, limited ? null : entity.differential, limited ? null : entity.treatment,
                limited ? null : entity.prognosis, entity.vitals, limited ? List.of() : repository.selections(id),
                limited ? List.of() : repository.amendments(id));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    String open(Identity actor, Open input) {
        if (!repository.veterinarians(id(actor)).stream().anyMatch(vet -> vet.id().equals(Long.toString(input.vetId())))) {
            throw new MedicalError(403, "La consulta debe quedar a tu cargo.");
        }
        if (input.appointmentId() != null) {
            agenda.start(id(actor), input.appointmentId(), input.petId(), input.vetId());
            if (repository.hasConsultation(input.appointmentId())) throw conflict("La cita ya tiene una consulta.");
        }
        var consultation = new Consultation();
        consultation.recordId = repository.recordForPet(input.petId());
        consultation.petId = input.petId();
        consultation.vetId = input.vetId();
        consultation.appointmentId = input.appointmentId();
        consultation.createdBy = id(actor);
        consultation.reason = input.reason().strip();
        repository.create(consultation);
        return consultation.id.toString();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Detail save(Identity actor, long id, Draft input) {
        var consultation = draft(actor, id, input.version(), false);
        validateVitals(input.vitals());
        var selected = new HashSet<Long>();
        for (var diagnosis : input.diagnoses()) {
            if (!selected.add(diagnosis.catalogId()) || !repository.validDiagnosis(diagnosis.catalogId())) {
                throw new MedicalError(422, "Selecciona diagnósticos válidos sin duplicados.");
            }
        }
        repository.bump(consultation);
        consultation.reason = input.reason().strip();
        consultation.examination = clean(input.examination());
        consultation.assessment = clean(input.assessment());
        consultation.differential = clean(input.differential());
        consultation.treatment = clean(input.treatment());
        consultation.prognosis = clean(input.prognosis());
        setVitals(consultation, input.vitals(), id(actor));
        consultation.updatedBy = id(actor);
        repository.setDiagnoses(id, input.diagnoses());
        repository.flush();
        return detail(actor, id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Detail measure(Identity actor, long id, Measurements input) {
        var consultation = draft(actor, id, input.version(), true);
        validateVitals(input.vitals());
        repository.bump(consultation);
        setVitals(consultation, input.vitals(), id(actor));
        consultation.updatedBy = id(actor);
        repository.flush();
        return detail(actor, id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Detail close(Identity actor, long id, Close input) {
        repository.summary(id, id(actor), false);
        var preview = repository.consultation(id, false);
        if (!owns(actor, preview)) throw new MedicalError(403, "Solo el responsable puede finalizar la consulta.");
        if (preview.appointmentId != null) agenda.lockForClosing(preview.appointmentId, preview.vetId);
        var consultation = draft(actor, id, input.version(), false);
        if (clean(consultation.assessment) == null || clean(consultation.treatment) == null) {
            throw new MedicalError(422, "Completa la evaluación y el plan antes de finalizar.");
        }
        consultation.closedAt = LocalDateTime.now(ZoneOffset.UTC);
        consultation.updatedBy = id(actor);
        if (consultation.vitals != null && consultation.vitals.weight() != null) {
            repository.recordWeight(consultation.petId, consultation.weightRecordedBy,
                    consultation.vitals.weight(), consultation.weightRecordedAt, id);
        }
        repository.flush();
        if (consultation.appointmentId != null) agenda.finish(id(actor), consultation.appointmentId);
        return detail(actor, id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Detail correct(Identity actor, long id, Correction input) {
        repository.summary(id, id(actor), false);
        var consultation = repository.consultation(id, true);
        if (!owns(actor, consultation)) throw new MedicalError(403, "Solo el responsable puede enmendar la consulta.");
        if (consultation.closedAt == null) throw conflict("Guarda los cambios en el borrador antes de cerrar.");
        repository.addAmendment(id, consultation.vetId, input);
        return detail(actor, id);
    }

    @Transactional
    void addDiagnosis(CatalogInput input) {
        try {
            repository.addDiagnosis(input);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("El código ya existe.");
        }
    }

    @Transactional
    void addVital(VitalInput input) {
        if (input.min().compareTo(input.max()) >= 0) throw new MedicalError(422, "El mínimo debe ser menor al máximo.");
        try {
            repository.addVital(input);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("El código ya existe.");
        }
    }

    private Consultation draft(Identity actor, long id, long version, boolean measurements) {
        repository.summary(id, id(actor), false);
        var consultation = repository.consultation(id, true);
        repository.refreshLocked(consultation);
        if ((!measurements || !assistant(actor)) && !owns(actor, consultation)) {
            throw new MedicalError(403, "Solo el veterinario responsable puede modificar los datos clínicos.");
        }
        if (consultation.closedAt != null) throw conflict("La consulta ya fue finalizada.");
        if (consultation.version != version) throw conflict("La consulta cambió. Vuelve a abrirla antes de guardar.");
        return consultation;
    }

    private boolean owns(Identity actor, Consultation consultation) {
        return actor.permissions().contains("CONSULTATION_WRITE") && repository.veterinarians(id(actor)).stream()
                .anyMatch(vet -> vet.id().equals(Long.toString(consultation.vetId)));
    }

    private static void setVitals(Consultation consultation, Vitals vitals, long actor) {
        var previous = consultation.vitals == null ? null : consultation.vitals.weight();
        var next = vitals == null ? null : vitals.weight();
        if (next == null) {
            consultation.weightRecordedAt = null;
            consultation.weightRecordedBy = null;
        } else if (previous == null || previous.compareTo(next) != 0) {
            consultation.weightRecordedAt = LocalDateTime.now(ZoneOffset.UTC);
            consultation.weightRecordedBy = actor;
        }
        consultation.vitals = vitals;
    }

    private void validateVitals(Vitals vitals) {
        if (vitals == null || vitals.extra() == null || vitals.extra().isEmpty()) return;
        var definitions = repository.vitals();
        vitals.extra().forEach((code, value) -> {
            var definition = definitions.stream().filter(item -> item.code().equals(code)).findFirst()
                    .orElseThrow(() -> new MedicalError(422, "El parámetro adicional no está configurado."));
            if (value.compareTo(definition.min()) < 0 || value.compareTo(definition.max()) > 0) {
                throw new MedicalError(422, "El parámetro " + code + " está fuera del rango configurado.");
            }
        });
    }

    private static boolean assistant(Identity actor) {
        return actor.permissions().contains("CONSULTATION_MEASURE") && !actor.permissions().contains("CONSULTATION_WRITE");
    }
    private static long id(Identity actor) { return Long.parseLong(actor.id()); }
    private static String clean(String value) { return value == null || value.isBlank() ? null : value.strip(); }
    private static MedicalError conflict(String message) { return new MedicalError(409, message); }
}
