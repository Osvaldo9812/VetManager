package com.vetmanager.medical;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

final class ConsultationDtos {
    private ConsultationDtos() {}

    enum Certainty { SUSPECTED, CONFIRMED }

    record Option(String id, String name) {}
    record VitalDefinition(String code, String name, String unit, BigDecimal min, BigDecimal max) {}
    record Catalog(List<Option> veterinarians, List<Option> diagnoses, List<VitalDefinition> vitals) {}
    record Vitals(@DecimalMin("0.001") @DecimalMax("99999") @Digits(integer=5,fraction=3) BigDecimal weight,
                  @DecimalMin("0.1") @DecimalMax("100") @Digits(integer=3,fraction=2) BigDecimal temperature,
                  @Min(1) @Max(3000) Integer heartRate, @Min(1) @Max(3000) Integer respiratoryRate,
                  @Size(max=30) Map<@Pattern(regexp="[A-Z][A-Z0-9_]{0,39}") String,
                  @NotNull @Digits(integer=9,fraction=3) BigDecimal> extra) {}
    record DiagnosisInput(@Positive long catalogId, @NotNull Certainty certainty) {}
    record Open(@Positive long petId, @Positive long vetId, @Positive Long appointmentId,
                @NotBlank @Size(max=4000) String reason) {}
    record Draft(@NotNull @PositiveOrZero Long version, @NotBlank @Size(max=4000) String reason,
                 @Size(max=4000) String examination, @Size(max=4000) String assessment,
                 @Size(max=4000) String differential, @Size(max=4000) String treatment,
                 @Size(max=4000) String prognosis, @Valid Vitals vitals,
                 @NotNull @Size(max=30) List<@NotNull @Valid DiagnosisInput> diagnoses) {}
    record Measurements(@NotNull @PositiveOrZero Long version, @NotNull @Valid Vitals vitals) {}
    record Close(@NotNull @PositiveOrZero Long version) {}
    record Correction(@NotBlank @Size(max=255) String reason, @NotBlank @Size(max=4000) String content) {}
    record CatalogInput(@NotBlank @Pattern(regexp="[A-Z][A-Z0-9_]{0,39}") String code,
                        @NotBlank @Size(max=160) String name) {}
    record VitalInput(@NotBlank @Pattern(regexp="[A-Z][A-Z0-9_]{0,39}") String code,
                      @NotBlank @Size(max=100) String name, @NotBlank @Size(max=30) String unit,
                      @NotNull @Digits(integer=9,fraction=3) BigDecimal min,
                      @NotNull @Digits(integer=9,fraction=3) BigDecimal max) {}
    record Summary(String id, String petId, String pet, String veterinarian, String reason,
                   Instant openedAt, Instant closedAt) {}
    record Selected(String catalogId, String name, Certainty certainty) {}
    record Amendment(String id, String veterinarian, Instant createdAt, String reason, String content) {}
    record Detail(Summary summary, long version, boolean editable, boolean measurementsOnly, boolean canAmend,
                  String examination, String assessment, String differential, String treatment, String prognosis,
                  Vitals vitals, List<Selected> diagnoses, List<Amendment> amendments) {}
}
