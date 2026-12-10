package com.vetmanager.medical;

import java.time.Instant;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

record Prescription(String id, String consultationId, int version, Instant issuedAt, String correctionReason,
                    Snapshot snapshot, Treatment treatment, List<PrescriptionItem> items) {
    record Clinic(@NotBlank @Size(max=160) String name, @NotBlank @Size(max=500) String address,
                  @NotBlank @Size(max=255) String contact) {}
    record ClinicSettings(Clinic clinic, long version) {}
    record ClinicInput(@NotNull @Valid Clinic clinic, @Min(-1) long version) {}
    record Professional(String name, String registration) {}
    record Profile(@NotBlank @Size(max=80) String registration) {}
    record Snapshot(Clinic clinic, Professional veterinarian, String petId, String patient,
                    String patientCode, String species, String owner, String zone) {}
    record Content(@NotNull @Valid Treatment treatment,
                   @NotEmpty @Size(max=20) List<@NotNull @Valid PrescriptionItem> items) {}
    record Issue(@Positive long consultationId, @NotNull @Valid Content content) {}
    record Correction(@Min(1) int expectedVersion, @NotBlank @Size(max=255) String reason,
                      @NotNull @Valid Content content) {}
    record Summary(String id, String consultationId, String patient, String veterinarian, int version, Instant issuedAt) {}
    record Visit(String id, String pet, String veterinarian) {}
    record Context(ClinicSettings settings, Professional profile, List<Visit> consultations) {}
}
