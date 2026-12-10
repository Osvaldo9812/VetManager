package com.vetmanager.pets;

import java.net.URI;
import java.util.List;

import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.pets.PetDtos.*;
import com.vetmanager.security.AuthService.Identity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Profile("mysql")
@RequestMapping("/api/v1/pets")
class PetController {
    private final PetService service;
    private final PetQueries queries;

    PetController(PetService service, PetQueries queries) {
        this.service = service;
        this.queries = queries;
    }

    @GetMapping
    PetPage list(@AuthenticationPrincipal Identity identity,
                 @RequestParam(required=false) @Size(max=120) String q,
                 @RequestParam(required=false) @Positive Long ownerId,
                 @RequestParam(required=false) @Positive Long speciesId,
                 @RequestParam(defaultValue="ACTIVE") State state,
                 @RequestParam(defaultValue="0") @Min(0) @Max(100000) int page,
                 @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return service.list(q, ownerId, speciesId, state, page, size, identity);
    }

    @GetMapping("/species")
    List<Option> species() {
        return queries.species();
    }

    @GetMapping("/species/{id}/breeds")
    List<Option> breeds(@PathVariable @Positive long id) {
        return queries.breeds(id);
    }

    @GetMapping("/owners")
    List<Option> owners(@RequestParam(required=false) @Size(max=120) String q,
                        @RequestParam(required=false) @Positive Long id,
                        @RequestParam(defaultValue="true") boolean activeOnly) {
        return queries.owners(q, id, activeOnly);
    }

    @GetMapping("/{id}")
    Detail detail(@AuthenticationPrincipal Identity identity, @PathVariable @Positive long id) {
        return service.detail(id, identity);
    }

    @PostMapping
    ResponseEntity<Summary> create(@AuthenticationPrincipal Identity actor, @Valid @RequestBody Input input) {
        Summary saved = service.create(actorId(actor), input);
        return ResponseEntity.created(URI.create("/api/v1/pets/" + saved.id())).body(saved);
    }

    @PutMapping("/{id}")
    Summary edit(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id,
                 @Valid @RequestBody Input input) {
        return service.edit(actorId(actor), id, input);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void archive(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id) {
        service.archive(actorId(actor), id);
    }

    @PutMapping("/{id}/clinical")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void clinical(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id,
                  @Valid @RequestBody ClinicalInput input) {
        service.clinical(actorId(actor), id, input);
    }

    @PostMapping("/{id}/weights")
    @ResponseStatus(HttpStatus.CREATED)
    void measure(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id,
                 @Valid @RequestBody WeightInput input) {
        service.measure(actor, id, input);
    }

    @GetMapping(value="/{id}/photo", produces=MediaType.IMAGE_JPEG_VALUE)
    ResponseEntity<byte[]> photo(@AuthenticationPrincipal Identity identity, @PathVariable @Positive long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_JPEG)
                .body(service.photo(id, identity));
    }

    @PutMapping(value="/{id}/photo", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void upload(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id,
                @RequestParam MultipartFile file) {
        service.savePhoto(actorId(actor), id, PetPhoto.sanitize(file));
    }

    @ExceptionHandler(PetError.class)
    ResponseEntity<ProblemDetail> petError(PetError error, HttpServletRequest request) {
        return ResponseEntity.status(error.status).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(ApiProblems.create(error.status, error.code, error.getMessage(), request));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> constraint(DataIntegrityViolationException error, HttpServletRequest request) {
        String message = error.getMostSpecificCause().getMessage();
        boolean chip = message != null && message.contains("uq_mascota_microchip");
        return petError(new PetError(HttpStatus.CONFLICT, chip ? "MICROCHIP_DUPLICADO" : "CONFLICTO_MASCOTA",
                chip ? "El microchip ya está registrado." : "La operación entra en conflicto con un registro existente."), request);
    }

    private long actorId(Identity identity) {
        return Long.parseLong(identity.id());
    }
}
