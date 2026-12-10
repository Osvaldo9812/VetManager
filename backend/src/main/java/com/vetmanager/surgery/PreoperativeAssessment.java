package com.vetmanager.surgery;

import java.time.Instant;
import jakarta.validation.constraints.*;
record PreoperativeAssessment(@NotNull @PastOrPresent Instant occurredAt,
                              @NotBlank @Size(max=4000) String assessment,@NotNull Boolean cleared,
                              @Size(max=255) String reason) {}
