package com.vetmanager.medical;

import java.net.URI;
import java.util.List;
import com.vetmanager.appointments.ConsultationAgenda;
import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.medical.ConsultationDtos.*;
import com.vetmanager.security.AuthService.Identity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("mysql")
@RequestMapping("/api/v1/consultations")
class ConsultationController {
    private final ConsultationService service;

    ConsultationController(ConsultationService service) { this.service = service; }

    @GetMapping
    ResponseEntity<List<Summary>> list(@AuthenticationPrincipal Identity actor, @RequestParam(required=false) @Positive Long pet,
                                       @RequestParam(defaultValue="0") @Min(0) @Max(100000) int page) {
        return privateResponse(service.history(actor, pet, page));
    }

    @GetMapping("/catalog")
    Catalog catalog(@AuthenticationPrincipal Identity actor) { return service.catalog(actor); }

    @GetMapping("/{id}")
    ResponseEntity<Detail> detail(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id) {
        return privateResponse(service.detail(actor, id));
    }

    @PostMapping
    ResponseEntity<Detail> open(@AuthenticationPrincipal Identity actor, @Valid @RequestBody Open input) {
        String id = service.open(actor, input);
        return ResponseEntity.created(URI.create("/api/v1/consultations/" + id)).cacheControl(CacheControl.noStore())
                .body(service.detail(actor, Long.parseLong(id)));
    }

    @PutMapping("/{id}")
    ResponseEntity<Detail> save(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id, @Valid @RequestBody Draft input) {
        return privateResponse(service.save(actor, id, input));
    }

    @PutMapping("/{id}/measurements")
    ResponseEntity<Detail> measure(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id,
                                   @Valid @RequestBody Measurements input) {
        return privateResponse(service.measure(actor, id, input));
    }

    @PostMapping("/{id}/close")
    ResponseEntity<Detail> close(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id, @Valid @RequestBody Close input) {
        return privateResponse(service.close(actor, id, input));
    }

    @PostMapping("/{id}/amendments")
    ResponseEntity<Detail> correct(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id,
                                   @Valid @RequestBody Correction input) {
        return privateResponse(service.correct(actor, id, input));
    }

    @PostMapping("/catalog/diagnoses")
    @ResponseStatus(HttpStatus.CREATED)
    void diagnosis(@Valid @RequestBody CatalogInput input) { service.addDiagnosis(input); }

    @PostMapping("/catalog/vitals")
    @ResponseStatus(HttpStatus.CREATED)
    void vital(@Valid @RequestBody VitalInput input) { service.addVital(input); }

    @ExceptionHandler(MedicalError.class)
    ResponseEntity<ProblemDetail> error(MedicalError error, HttpServletRequest request) {
        return problem(HttpStatus.valueOf(error.status), error.getMessage(), request);
    }

    @ExceptionHandler(ConsultationAgenda.Conflict.class)
    ResponseEntity<ProblemDetail> agendaError(ConsultationAgenda.Conflict error, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, error.getMessage(), request);
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String message, HttpServletRequest request) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).cacheControl(CacheControl.noStore())
                .body(ApiProblems.create(status, "CONSULTA_" + status.value(), message, request));
    }

    private static <T> ResponseEntity<T> privateResponse(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
