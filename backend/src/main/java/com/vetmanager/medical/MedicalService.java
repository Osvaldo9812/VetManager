package com.vetmanager.medical;

import java.util.ArrayList;
import java.util.Comparator;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

@Service
@Profile("mysql")
class MedicalService {
    private final MedicalRepository repository;

    MedicalService(MedicalRepository repository) { this.repository = repository; }

    @Transactional(readOnly = true)
    MedicalRecord read(long pet, long actor) {
        long vet = repository.authorizedVet(pet, actor);
        var patient = repository.patient(pet, false);
        var history = repository.history(patient.recordId());
        var attachments = repository.attachments(patient.recordId());
        var events = new ArrayList<>(repository.clinicalEvents(patient.recordId(), pet, vet, actor));
        history.forEach(entry -> events.add(new MedicalRecord.TimelineItem(entry.corrects() == null
                ? entry.kind().name() : "CORRECTION", entry.corrects() == null ? entry.occurredAt() : entry.recordedAt(),
                entry.title(), entry.corrects() == null ? entry.content() : entry.correctionReason(), entry.veterinarian())));
        attachments.forEach(file -> events.add(new MedicalRecord.TimelineItem("ATTACHMENT", file.recordedAt(),
                file.name(), null, file.veterinarian())));
        events.sort(Comparator.comparing(MedicalRecord.TimelineItem::occurredAt).reversed());
        return new MedicalRecord(Long.toString(pet), patient.name(), patient.archived(), patient.allergies(), patient.chronic(),
                history, events, attachments);
    }

    @Transactional
    void append(long pet, long actor, MedicalHistory.Input input) {
        long vet = repository.authorizedVet(pet, actor);
        var patient = writable(pet);
        repository.append(patient.recordId(), vet, input, null, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    void correct(long pet, long actor, long id, MedicalHistory.Correction input) {
        long vet = repository.authorizedVet(pet, actor);
        var patient = writable(pet);
        var original = repository.entry(patient.recordId(), id);
        if (original.superseded()) throw new MedicalError(409, "El registro ya fue corregido. Selecciona la versión vigente.");
        repository.append(patient.recordId(), vet,
                new MedicalHistory.Input(original.kind(), input.title(), input.content(), original.occurredAt()),
                id, input.reason().strip());
    }

    @Transactional
    void attach(long pet, long actor, String name, byte[] data) {
        long vet = repository.authorizedVet(pet, actor);
        var patient = writable(pet);
        try {
            var file = com.vetmanager.common.files.ClinicalDocuments.validate(name, data);
            repository.attach(patient.recordId(), vet, file.name(), file.type(), file.bytes());
        } catch (com.vetmanager.common.files.ClinicalDocuments.InvalidFile error) {
            throw new MedicalError(error.status, error.getMessage());
        }
    }

    @Transactional(readOnly = true)
    MedicalAttachment.Download download(long pet, long actor, long id) {
        repository.authorizedVet(pet, actor);
        return repository.download(repository.patient(pet, false).recordId(), id);
    }

    private MedicalRepository.Patient writable(long pet) {
        var patient = repository.patient(pet, true);
        if (patient.archived()) throw new MedicalError(409, "El expediente del paciente archivado es de solo lectura.");
        return patient;
    }
}
