package com.vetmanager.medical;

import java.time.LocalDate;
import jakarta.validation.constraints.*;

record TreatmentSchedule(@NotBlank @Size(max=255) String frequency,
                         @NotBlank @Size(max=255) String duration,
                         LocalDate startsOn, LocalDate endsOn) {}
