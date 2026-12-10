package com.vetmanager.medical;

import java.time.Instant;
import jakarta.validation.constraints.*;

record MedicalHistory(String id, Kind kind, String title, String content, Instant occurredAt, Instant recordedAt,
                      String veterinarian, String corrects, String correctionReason, boolean superseded) {
    enum Kind { BACKGROUND, DIAGNOSIS, TREATMENT, ALLERGY }

    record Input(@NotNull Kind kind, @NotBlank @Size(max = 120) String title,
                 @NotBlank @Size(max = 4000) String content, @NotNull @PastOrPresent Instant occurredAt) {}
    record Correction(@NotBlank @Size(max = 120) String title, @NotBlank @Size(max = 4000) String content,
                      @NotBlank @Size(max = 255) String reason) {}
}
