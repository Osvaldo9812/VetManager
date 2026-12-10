package com.vetmanager.pets;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

final class PetDtos {
    private PetDtos() {}
    enum BirthPrecision { EXACTA, ESTIMADA, DESCONOCIDA }
    enum Sex { MALE, FEMALE, UNKNOWN }
    enum State { ACTIVE, ARCHIVED, ALL }
    record Input(@NotBlank @Size(max=255) String name, @NotNull @Positive Long speciesId,
                 @Positive Long breedId, @NotNull Sex sex, LocalDate birthDate,
                 @NotNull BirthPrecision birthPrecision, @Size(max=100) String color,
                 @Size(max=24) String microchip, Boolean sterilized, @Size(max=2000) String notes,
                 @NotNull @Positive Long ownerId, @Valid WeightInput initialWeight) {}
    record ClinicalInput(@Size(max=2000) String allergies, @Size(max=2000) String chronicConditions) {}
    record WeightInput(@NotNull @DecimalMin("0.001") @Digits(integer=5, fraction=3) BigDecimal kg,
                       @NotNull Instant measuredAt, @NotBlank @Size(max=160) String context) {}
    record Option(String id, String name) {}
    record Summary(String id, String code, String name, Option species, Option owner, boolean active) {}
    record PetPage(List<Summary> items, long total, int page, int size) {}
    record Age(int years, int months, int days) {}
    record Weight(String id, BigDecimal kg, Instant measuredAt, String context) {}
    record Visit(String id, Instant createdAt, Instant closedAt, String reason) {}
    record Vaccine(String id, Instant appliedAt, String product, String batch, LocalDate nextDate) {}
    record Clinical(String allergies, String chronicConditions, List<Visit> consultations, List<Vaccine> vaccines) {}
    record Detail(Summary pet, Option breed, Sex sex, LocalDate birthDate, BirthPrecision birthPrecision,
                  Age age, String color, String microchip, Boolean sterilized, String notes, boolean photo,
                  boolean canEditClinical, boolean canMeasure, Clinical clinical, List<Weight> weights) {}
}
