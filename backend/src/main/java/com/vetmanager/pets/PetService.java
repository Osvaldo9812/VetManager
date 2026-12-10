package com.vetmanager.pets;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.vetmanager.pets.PetDtos.*;
import com.vetmanager.security.AuthService.Identity;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("mysql")
class PetService {
    private final PetRepository pets;
    private final PetQueries queries;

    PetService(PetRepository pets, PetQueries queries) {
        this.pets = pets;
        this.queries = queries;
    }

    @Transactional(readOnly = true)
    PetPage list(String q, Long owner, Long species, State state, int page, int size, Identity identity) {
        Long scopedActor = identity.permissions().contains("PETS_READ") ? null : Long.valueOf(identity.id());
        return queries.page(q, owner, species, state, page, size, scopedActor);
    }

    @Transactional(readOnly = true)
    Detail detail(long id, Identity identity) {
        requireRead(id, identity);
        Pet pet = pets.findById(id).orElseThrow(PetError::missing);
        long actor = Long.parseLong(identity.id());
        boolean clinical = identity.permissions().contains("PETS_CLINICAL") && queries.scope(id, actor, false);
        boolean measure = identity.permissions().contains("PETS_MEASURE")
                && (clinical || queries.scope(id, actor, !identity.permissions().contains("PETS_CLINICAL")));
        return new Detail(queries.summary(id), queries.breed(pet.breedId).orElse(null), Sex.valueOf(pet.sex),
                pet.birthDate, pet.birthPrecision, PetRules.age(pet.birthDate, LocalDate.now(ZoneOffset.UTC)),
                pet.color, pet.microchip, pet.sterilized, pet.notes, queries.hasPhoto(id),
                clinical && pet.archivedAt == null, measure && pet.archivedAt == null,
                clinical ? new Clinical(pet.allergies, pet.chronicConditions, queries.visits(id, actor),
                        queries.vaccines(id, actor)) : null, clinical || measure ? queries.weights(id) : List.of());
    }

    @Transactional(readOnly = true)
    byte[] photo(long id, Identity identity) {
        requireRead(id, identity);
        return queries.photo(id);
    }

    private void requireRead(long id, Identity identity) {
        if (!identity.permissions().contains("PETS_READ") && !queries.scope(id, Long.parseLong(identity.id()), true)) {
            throw PetError.missing();
        }
    }

    @Transactional
    Summary create(long actor, Input input) {
        queries.lockOwner(input.ownerId());
        Pet pet = new Pet();
        pet.code = "M-" + UUID.randomUUID().toString().replace("-", "");
        pet.createdBy = actor;
        apply(pet, actor, input);
        pets.saveAndFlush(pet);
        queries.linkOwner(pet.id, input.ownerId(), actor);
        queries.createRecord(pet.id, actor);
        if (input.initialWeight() != null) {
            validateWeight(input.initialWeight());
            queries.addWeight(pet.id, actor, input.initialWeight());
        }
        queries.audit(actor, pet.id, "CREAR_MASCOTA");
        return queries.summary(pet.id);
    }

    @Transactional
    Summary edit(long actor, long id, Input input) {
        if (input.initialWeight() != null) throw PetError.invalid("Registra el peso como una medición separada.");
        Pet pet = active(id);
        queries.lockOwner(input.ownerId());
        apply(pet, actor, input);
        if (queries.currentOwner(id).filter(input.ownerId()::equals).isEmpty()) {
            queries.closeOwner(id, actor);
            queries.linkOwner(id, input.ownerId(), actor);
        }
        pets.flush();
        queries.audit(actor, id, "EDITAR_MASCOTA");
        return queries.summary(id);
    }

    @Transactional
    void archive(long actor, long id) {
        Pet pet = pets.lockById(id).orElseThrow(PetError::missing);
        if (pet.archivedAt == null) {
            if (queries.hospitalized(id)) {
                throw new PetError(org.springframework.http.HttpStatus.CONFLICT,"PACIENTE_HOSPITALIZADO",
                        "Completa el alta hospitalaria antes de archivar al paciente.");
            }
            if (queries.surgicalCaseOpen(id)) {
                throw new PetError(org.springframework.http.HttpStatus.CONFLICT,"EPISODIO_QUIRURGICO_ABIERTO",
                        "Completa o cancela el episodio quirúrgico antes de archivar al paciente.");
            }
            if (queries.laboratoryPending(id)) {
                throw new PetError(org.springframework.http.HttpStatus.CONFLICT,"ESTUDIOS_PENDIENTES",
                        "Completa o cancela los estudios y revisa los resultados vigentes antes de archivar al paciente.");
            }
            pet.archivedAt = LocalDateTime.now(ZoneOffset.UTC);
            pet.updatedBy = actor;
            queries.closeOwner(id, actor);
            queries.audit(actor, id, "ARCHIVAR_MASCOTA");
        }
    }

    @Transactional
    void clinical(long actor, long id, ClinicalInput input) {
        Pet pet = active(id);
        if (!queries.scope(id, actor, false)) throw PetError.forbidden();
        pet.allergies = PetRules.text(input.allergies());
        pet.chronicConditions = PetRules.text(input.chronicConditions());
        pet.updatedBy = actor;
        queries.audit(actor, id, "EDITAR_PERFIL_CLINICO_MASCOTA");
    }

    @Transactional
    void measure(Identity identity, long id, WeightInput input) {
        active(id);
        long actor = Long.parseLong(identity.id());
        if (!queries.scope(id, actor, !identity.permissions().contains("PETS_CLINICAL"))) throw PetError.forbidden();
        validateWeight(input);
        queries.addWeight(id, actor, input);
        queries.audit(actor, id, "REGISTRAR_PESO_MASCOTA");
    }

    @Transactional
    void savePhoto(long actor, long id, byte[] image) {
        active(id);
        queries.savePhoto(id, actor, image);
        queries.audit(actor, id, "ACTUALIZAR_FOTO_MASCOTA");
    }

    private void apply(Pet pet, long actor, Input input) {
        PetRules.birth(input.birthDate(), input.birthPrecision(), LocalDate.now(ZoneOffset.UTC));
        queries.requireCatalog(input.speciesId(), input.breedId());
        pet.name = input.name().strip();
        pet.speciesId = input.speciesId();
        pet.breedId = input.breedId();
        pet.sex = input.sex().name();
        pet.birthDate = input.birthDate();
        pet.birthPrecision = input.birthPrecision();
        pet.color = PetRules.text(input.color());
        pet.microchip = PetRules.microchip(input.microchip());
        pet.sterilized = input.sterilized();
        pet.notes = PetRules.text(input.notes());
        pet.updatedBy = actor;
    }

    private Pet active(long id) {
        Pet pet = pets.lockById(id).orElseThrow(PetError::missing);
        if (pet.archivedAt != null) {
            throw new PetError(HttpStatus.CONFLICT, "MASCOTA_ARCHIVADA", "La mascota archivada es de solo lectura.");
        }
        return pet;
    }

    private void validateWeight(WeightInput input) {
        if (input.measuredAt().isAfter(Instant.now()) || input.measuredAt().isBefore(Instant.parse("1000-01-01T00:00:00Z"))) {
            throw PetError.invalid("La fecha de medición debe ser válida y no puede estar en el futuro.");
        }
    }
}
