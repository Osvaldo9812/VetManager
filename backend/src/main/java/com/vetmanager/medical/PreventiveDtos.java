package com.vetmanager.medical;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import jakarta.validation.constraints.*;

final class PreventiveDtos {
    private PreventiveDtos() {}
    enum Kind { VACUNA, DESPARASITACION }
    record ProductInput(@NotBlank @Pattern(regexp="[A-Z0-9][A-Z0-9_-]{0,79}") String sku,
                        @NotBlank @Size(max=255) String name, @NotNull Kind kind,
                        @NotBlank @Size(max=160) String manufacturer,
                        @NotBlank @Size(max=80) String unit, boolean lotControlled) {}
    record LotInput(@Positive long productId, @NotBlank @Size(max=80) String code,
                    @NotNull LocalDate expiresAt) {}
    record Product(String id, String name, Kind kind, String manufacturer, String unit, boolean lotControlled) {}
    record Lot(String id, String productId, String code, LocalDate expiresAt, String origin) {}
    record Visit(String id, String pet, String veterinarian) {}
    record Catalog(List<Vaccine> vaccines, List<DewormingProduct> dewormingProducts,
                   List<Lot> lots, List<Visit> consultations, String zone, LocalDate today) {}
    record ApplicationInput(@Positive long consultationId, @Positive long productId, @Positive Long lotId,
                            @NotNull @PastOrPresent Instant appliedAt,
                            @NotNull @DecimalMin("0.000001") @Digits(integer=12,fraction=6) BigDecimal dose,
                            @NotBlank @Size(max=80) String unit, @NotBlank @Size(max=80) String route,
                            LocalDate nextDate, @Size(max=4000) String notes, @Positive Long followsId,
                            @DecimalMin("0.000001") @Digits(integer=12,fraction=6) BigDecimal stockQuantity) {}
    record Application(String id, Kind kind, String product, String petId, String pet, Instant appliedAt,
                       String lot, String manufacturer, BigDecimal dose, String unit, String route,
                       String veterinarian, String recordedBy, LocalDate nextDate, String notes,
                       String followsId, boolean followed) {}
    record ScheduleItem(String id, Kind kind, String productId, String product, String petId, String pet, LocalDate dueDate, String status) {}
    record History(String zone, LocalDate today, List<VaccineApplication> vaccines, List<DewormingApplication> dewormings) {}
    record Calendar(String zone, LocalDate today, List<ScheduleItem> items) {}
}
