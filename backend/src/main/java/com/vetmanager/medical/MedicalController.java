package com.vetmanager.medical;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.security.AuthService.Identity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Profile("mysql")
@RequestMapping("/api/v1/medical-records/{pet}")
class MedicalController {
    private final MedicalService service;

    MedicalController(MedicalService service) { this.service = service; }

    @GetMapping
    ResponseEntity<MedicalRecord> read(@PathVariable @Positive long pet, @AuthenticationPrincipal Identity identity) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.read(pet, actor(identity)));
    }

    @PostMapping("/history")
    @ResponseStatus(HttpStatus.CREATED)
    void append(@PathVariable @Positive long pet, @AuthenticationPrincipal Identity identity,
                @Valid @RequestBody MedicalHistory.Input input) {
        service.append(pet, actor(identity), input);
    }

    @PostMapping("/history/{id}/corrections")
    @ResponseStatus(HttpStatus.CREATED)
    void correct(@PathVariable @Positive long pet, @PathVariable @Positive long id,
                 @AuthenticationPrincipal Identity identity, @Valid @RequestBody MedicalHistory.Correction input) {
        service.correct(pet, actor(identity), id, input);
    }

    @PostMapping(value = "/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    void attach(@PathVariable @Positive long pet, @AuthenticationPrincipal Identity identity,
                @RequestParam("file") MultipartFile file) throws IOException {
        service.attach(pet, actor(identity), file.getOriginalFilename(), file.getBytes());
    }

    @GetMapping("/attachments/{id}")
    ResponseEntity<byte[]> download(@PathVariable @Positive long pet, @PathVariable @Positive long id,
                                    @AuthenticationPrincipal Identity identity) {
        var file = service.download(pet, actor(identity), id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.name(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff").body(file.bytes());
    }

    @ExceptionHandler(MedicalError.class)
    ResponseEntity<ProblemDetail> error(MedicalError error, HttpServletRequest request) {
        return ResponseEntity.status(error.status).cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(ApiProblems.create(HttpStatus.valueOf(error.status), "EXPEDIENTE_" + error.status, error.getMessage(), request));
    }

    private static long actor(Identity identity) { return Long.parseLong(identity.id()); }
}
