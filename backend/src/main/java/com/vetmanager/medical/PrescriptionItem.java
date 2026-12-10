package com.vetmanager.medical;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

record PrescriptionItem(@NotBlank @Size(max=255) String medicine,
                        @NotNull @DecimalMin("0.000001") @Digits(integer=12,fraction=6)
                        @JsonFormat(shape=JsonFormat.Shape.STRING) BigDecimal dose,
                        @NotBlank @Size(max=80) String unit,
                        @NotBlank @Size(max=80) String route,
                        @NotNull @Valid TreatmentSchedule schedule,
                        @Size(max=4000) String instructions) {}
