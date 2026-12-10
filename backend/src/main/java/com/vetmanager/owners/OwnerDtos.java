package com.vetmanager.owners;

import java.time.Instant;
import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

final class OwnerDtos {

    private OwnerDtos() {}

    enum State { ACTIVE, ARCHIVED, ALL }

    record Input(@NotBlank @Size(max = 120) String firstName,
                 @NotBlank @Size(max = 160) String lastName,
                 @Size(max = 40) String phone,
                 @Email @Size(max = 254) String email,
                 @Size(max = 255) String address,
                 @Size(max = 160) String emergencyName,
                 @Size(max = 40) String emergencyPhone,
                 boolean confirmDuplicate) {
        @Override
        public String toString() {
            return "OwnerInput[redacted]";
        }
    }

    record Summary(String id, String firstName, String lastName, String phone, String email, Instant registeredAt,
                   boolean active) {}
    record Detail(Summary owner, String address, String emergencyName, String emergencyPhone,
                  Instant archivedAt, List<PetLink> pets) {}
    record PetLink(String id, String petId, String code, String name, String species, Instant from, Instant until) {}
    record OwnerPage(List<Summary> items, long total, int page, int size) {}
}
