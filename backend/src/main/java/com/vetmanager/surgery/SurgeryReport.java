package com.vetmanager.surgery;

import java.time.Instant;
import jakarta.validation.constraints.*;
record SurgeryReport(@NotNull @PastOrPresent Instant occurredAt,@NotBlank @Size(max=4000) String procedure,
                     @NotBlank @Size(max=4000) String findings,@NotBlank @Size(max=4000) String complications,
                     @NotBlank @Size(max=4000) String outcome,@Size(max=255) String correctionReason) {}
