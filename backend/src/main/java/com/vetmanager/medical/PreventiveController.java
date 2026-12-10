package com.vetmanager.medical;

import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.medical.PreventiveDtos.*;
import com.vetmanager.security.AuthService.Identity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import java.time.LocalDate;

@RestController
@Profile("mysql")
@RequestMapping("/api/v1/preventive")
class PreventiveController {
    private final PreventiveService service;
    PreventiveController(PreventiveService service) { this.service=service; }

    @GetMapping("/catalog")
    ResponseEntity<Catalog> catalog(@AuthenticationPrincipal Identity actor) { return response(service.catalog(actor)); }

    @PostMapping("/catalog/products")
    @ResponseStatus(HttpStatus.CREATED)
    void product(@AuthenticationPrincipal Identity actor,@Valid @RequestBody ProductInput input) { service.product(actor,input); }

    @PostMapping("/catalog/lots")
    @ResponseStatus(HttpStatus.CREATED)
    void lot(@AuthenticationPrincipal Identity actor,@Valid @RequestBody LotInput input) { service.lot(actor,input); }

    @PostMapping("/applications")
    @ResponseStatus(HttpStatus.CREATED)
    void apply(@AuthenticationPrincipal Identity actor,@Valid @RequestBody ApplicationInput input) { service.apply(actor,input); }

    @GetMapping("/pets/{pet}")
    ResponseEntity<History> history(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long pet) {
        return response(service.history(actor,pet));
    }

    @GetMapping("/calendar")
    ResponseEntity<Calendar> calendar(@AuthenticationPrincipal Identity actor,@RequestParam LocalDate from,@RequestParam LocalDate until) {
        return response(service.calendar(actor,from,until));
    }

    @GetMapping("/reminders")
    ResponseEntity<Calendar> reminders(@AuthenticationPrincipal Identity actor,@RequestParam(defaultValue="7") @Min(0) @Max(365) int days) {
        return response(service.reminders(actor,days));
    }

    @ExceptionHandler(MedicalError.class)
    ResponseEntity<ProblemDetail> error(MedicalError error,HttpServletRequest request) {
        var status=HttpStatus.valueOf(error.status);
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).cacheControl(CacheControl.noStore())
                .body(ApiProblems.create(status,"PREVENTIVO_"+error.status,error.getMessage(),request));
    }

    @ExceptionHandler(com.vetmanager.inventory.InventoryException.class)
    ResponseEntity<ProblemDetail> stockError(com.vetmanager.inventory.InventoryException error,HttpServletRequest request) {
        var status=HttpStatus.valueOf(error.status);
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).cacheControl(CacheControl.noStore())
                .body(ApiProblems.create(status,"INVENTARIO_"+error.status,error.getMessage(),request));
    }

    private static <T> ResponseEntity<T> response(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
