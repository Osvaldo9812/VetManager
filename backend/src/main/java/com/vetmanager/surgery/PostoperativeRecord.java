package com.vetmanager.surgery;

import java.time.Instant;
import jakarta.validation.constraints.*;
record PostoperativeRecord(@NotNull @PastOrPresent Instant occurredAt,@NotBlank @Size(max=4000) String evolution,
                           @NotBlank @Size(max=4000) String plan) {}
