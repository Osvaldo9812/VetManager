package com.vetmanager.hospitalization;

import java.net.URI;
import java.util.List;
import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.hospitalization.HospitalizationDtos.*;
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
@RequestMapping("/api/v1/hospitalizations")
class HospitalizationController {
    private final HospitalizationService service;
    HospitalizationController(HospitalizationService service) { this.service=service; }

    @GetMapping("/context")
    ResponseEntity<Context> context(@AuthenticationPrincipal Identity actor) { return response(service.context(actor)); }

    @PostMapping("/kennels")
    @ResponseStatus(HttpStatus.CREATED)
    void kennel(@AuthenticationPrincipal Identity actor,@Valid @RequestBody KennelInput input) { service.addKennel(actor,input); }

    @PutMapping("/kennels/{id}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void kennelStatus(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody KennelStatus input) {
        service.kennelStatus(actor,id,input);
    }

    @GetMapping
    ResponseEntity<List<Summary>> history(@AuthenticationPrincipal Identity actor,@RequestParam(required=false) @Positive Long pet,
            @RequestParam(defaultValue="ACTIVE") State state,@RequestParam(defaultValue="0") @Min(0) @Max(100000) int page) {
        return response(service.history(actor,pet,state,page));
    }

    @GetMapping("/{id}")
    ResponseEntity<Hospitalization> detail(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id) {
        return response(service.detail(actor,id));
    }

    @PostMapping
    ResponseEntity<Hospitalization> admit(@AuthenticationPrincipal Identity actor,@Valid @RequestBody Admission input) {
        Hospitalization result=service.admit(actor,input);
        return ResponseEntity.created(URI.create("/api/v1/hospitalizations/"+result.patient().id()))
                .cacheControl(CacheControl.noStore()).body(result);
    }

    @PutMapping("/{id}/kennel")
    ResponseEntity<Hospitalization> transfer(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,
                                             @Valid @RequestBody Transfer input) {
        return response(service.transfer(actor,id,input));
    }

    @PostMapping("/{id}/monitoring")
    ResponseEntity<Hospitalization> monitor(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,
                                            @Valid @RequestBody Monitoring input) {
        return response(service.monitor(actor,id,input));
    }

    @PostMapping("/{id}/feeding")
    ResponseEntity<Hospitalization> feed(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,
                                         @Valid @RequestBody Feeding input) {
        return response(service.feed(actor,id,input));
    }

    @PostMapping("/{id}/medication")
    ResponseEntity<Hospitalization> medication(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,
                                               @Valid @RequestBody Medication input) {
        return response(service.medicate(actor,id,input));
    }

    @PostMapping("/{id}/discharge")
    ResponseEntity<Hospitalization> discharge(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,
                                              @Valid @RequestBody Discharge input) {
        return response(service.discharge(actor,id,input));
    }

    @ExceptionHandler(HospitalizationError.class)
    ResponseEntity<ProblemDetail> error(HospitalizationError error,HttpServletRequest request) {
        var status=HttpStatus.valueOf(error.status);
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).cacheControl(CacheControl.noStore())
                .body(ApiProblems.create(status,"HOSPITALIZACION_"+error.status,error.getMessage(),request));
    }

    private static <T> ResponseEntity<T> response(T value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value);
    }
}
