package com.vetmanager.hospitalization;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

final class HospitalizationDtos {
    private HospitalizationDtos() {}
    enum State { ACTIVE, DISCHARGED, ALL }
    record Summary(String id,String consultationId,String petId,String patient,String veterinarian,
                   String reason,Instant admittedAt,Instant dischargedAt,String kennelId,String kennel) {}
    record Visit(String id,String patient,String veterinarian) {}
    record Context(List<Kennel> kennels,List<Visit> consultations,String zone,LocalDate today) {}
    record KennelInput(@NotBlank @Size(max=80) String code,@NotBlank @Size(max=255) String description) {}
    record KennelStatus(@NotNull Boolean active) {}
    record Admission(@Positive long consultationId,@Positive long kennelId,@NotBlank @Size(max=4000) String reason) {}
    record Transfer(@Positive long kennelId) {}
    record Monitoring(@NotNull @PastOrPresent Instant occurredAt,
                      @DecimalMin("0.001") @DecimalMax("99999.999") @Digits(integer=5,fraction=3) BigDecimal weight,
                      @DecimalMin("0.1") @DecimalMax("100") @Digits(integer=3,fraction=2) BigDecimal temperature,
                      @Min(1) @Max(3000) Integer heartRate,@Min(1) @Max(3000) Integer respiratoryRate,
                      @NotBlank @Size(max=4000) String notes) {}
    record Feeding(@NotNull @PastOrPresent Instant occurredAt,@NotBlank @Size(max=255) String food,
                   @NotNull @DecimalMin("0") @Digits(integer=12,fraction=6) BigDecimal amount,
                   @NotBlank @Size(max=80) String unit,@NotBlank @Size(max=255) String tolerance,
                   @Size(max=4000) String notes) {}
    record Medication(@NotNull @PastOrPresent Instant occurredAt,@Positive long prescriptionItemId,
                      @NotNull @DecimalMin("0.000001") @Digits(integer=12,fraction=6) BigDecimal dose,
                      @Size(max=4000) String notes) {}
    record Discharge(@NotBlank @Size(max=160) String condition,@NotBlank @Size(max=4000) String summary,
                     @NotBlank @Size(max=4000) String instructions,LocalDate followUpDate) {}
    record Order(String id,String medicine,@JsonFormat(shape=JsonFormat.Shape.STRING) BigDecimal dose,
                 String unit,String route,String frequency,String duration,int version) {}
}

final class HospitalizationError extends RuntimeException {
    final int status;
    HospitalizationError(int status,String message) { super(message); this.status=status; }
}
