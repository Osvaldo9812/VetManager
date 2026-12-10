package com.vetmanager.medical;

import java.net.URI;
import java.util.List;
import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.medical.Prescription.*;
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
@RequestMapping("/api/v1/prescriptions")
class PrescriptionController {
    private final PrescriptionService service;
    PrescriptionController(PrescriptionService service) { this.service=service; }

    @GetMapping("/context")
    ResponseEntity<Context> context(@AuthenticationPrincipal Identity actor) { return response(service.context(actor)); }

    @PutMapping("/settings")
    ResponseEntity<ClinicSettings> settings(@AuthenticationPrincipal Identity actor,@Valid @RequestBody ClinicInput input) {
        return response(service.settings(actor,input));
    }

    @PutMapping("/profile")
    ResponseEntity<Professional> profile(@AuthenticationPrincipal Identity actor,@Valid @RequestBody Prescription.Profile input) {
        return response(service.profile(actor,input));
    }

    @GetMapping
    ResponseEntity<List<Summary>> history(@AuthenticationPrincipal Identity actor,@RequestParam(required=false) @Positive Long pet,
                                          @RequestParam(defaultValue="0") @Min(0) @Max(100000) int page) {
        return response(service.history(actor,pet,page));
    }

    @GetMapping("/{id}")
    ResponseEntity<Prescription> get(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,
                                     @RequestParam(required=false) @Min(1) Integer version) {
        return response(service.get(actor,id,version));
    }

    @GetMapping(value="/{id}/pdf",produces=MediaType.APPLICATION_PDF_VALUE)
    ResponseEntity<byte[]> pdf(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,
                                @RequestParam(required=false) @Min(1) Integer version) {
        var pdf=service.pdf(actor,id,version);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(pdf.filename()).build().toString())
                .header("X-Content-Type-Options","nosniff").body(pdf.bytes());
    }

    @PostMapping
    ResponseEntity<Prescription> issue(@AuthenticationPrincipal Identity actor,@Valid @RequestBody Issue input) {
        var result=service.issue(actor,input);
        return ResponseEntity.created(URI.create("/api/v1/prescriptions/"+result.id())).cacheControl(CacheControl.noStore()).body(result);
    }

    @PostMapping("/{id}/corrections")
    ResponseEntity<Prescription> correct(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,
                                         @Valid @RequestBody Correction input) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(service.correct(actor,id,input));
    }

    @ExceptionHandler(MedicalError.class)
    ResponseEntity<ProblemDetail> error(MedicalError error,HttpServletRequest request) {
        var status=HttpStatus.valueOf(error.status);
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).cacheControl(CacheControl.noStore())
                .body(ApiProblems.create(status,"RECETA_"+error.status,error.getMessage(),request));
    }

    private static <T> ResponseEntity<T> response(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
