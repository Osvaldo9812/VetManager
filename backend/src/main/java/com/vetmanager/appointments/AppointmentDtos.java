package com.vetmanager.appointments;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

final class AppointmentDtos {
    private AppointmentDtos() {}
    enum Status { PENDING, CONFIRMED, CHECKED_IN, IN_PROGRESS, COMPLETED, CANCELLED, NO_SHOW }
    record SlotInput(@NotNull @Positive Long vetId, @NotNull LocalDate date, @NotNull LocalTime time,
                     @NotNull @Min(5) @Max(480) Integer duration) {}
    record Create(@NotNull @Positive Long ownerId, @NotNull @Positive Long petId,
                  @NotBlank @Size(max=255) String reason, @NotNull @Valid SlotInput slot) {}
    record Reschedule(@NotNull @Valid SlotInput slot, @NotBlank @Size(max=255) String reason) {}
    record Transition(@NotNull Status status, @Size(max=255) String reason) {}
    record Option(String id, String name) {}
    record Row(String id, String petId, String pet, String owner, String vetId, String vet, Instant start, Instant end,
               LocalDate date, LocalTime time, int duration, String reason, Status status, String updatedBy) {}
    record Snapshot(String vetId, Instant start, Instant end, Status status) {}
    record Event(String id, String type, String actor, Instant changedAt, String reason, Snapshot before, Snapshot after) {}
    record Detail(Row appointment, List<Event> history) {}
    record Calendar(String zone, LocalDate today, List<Row> appointments) {}
    record Availability(String zone, List<LocalTime> times) {}
    record Window(@Min(1) @Max(7) int day, @NotNull LocalTime start, @NotNull LocalTime end) {}
    record Block(@NotNull LocalDate date, @NotNull LocalTime start, @NotNull LocalTime end,
                 @NotBlank @Size(max=255) String reason) {}
    record ScheduleInput(@NotNull @Size(max=35) List<@NotNull @Valid Window> windows,
                         @NotNull @Size(max=60) List<@NotNull @Valid Block> blocks) {}
    record Schedule(String zone, Option user, List<Window> windows, List<Block> blocks) {}
}
