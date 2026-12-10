package com.vetmanager.surgery;

import java.time.Instant;
import jakarta.validation.constraints.*;
record AnesthesiaRecord(@NotNull @PastOrPresent Instant occurredAt,@NotBlank @Size(max=4000) String protocol,
                        @NotBlank @Size(max=4000) String monitoring) {}
