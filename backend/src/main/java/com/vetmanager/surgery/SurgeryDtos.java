package com.vetmanager.surgery;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.*;

final class SurgeryDtos {
    private SurgeryDtos() {}
    enum State { SCHEDULED, IN_PROGRESS, COMPLETED, CANCELLED }
    record Summary(String id,String consultationId,String petId,String patient,String veterinarian,String procedure,
                   SurgerySchedule schedule,State state,Instant startedAt,Instant endedAt,long version,boolean patientActive) {}
    record Visit(String id,String patient,String veterinarian) {}
    record Staff(String id,String name) {}
    record Context(List<Visit> consultations,List<Staff> staff,String zone,LocalDate today) {}
    record Plan(@Positive long consultationId,@NotBlank @Size(max=255) String procedure,
                @NotNull @Future Instant startsAt,@Min(1) @Max(1440) int duration) {}
    record Reschedule(@PositiveOrZero long version,@NotNull @Future Instant startsAt,@Min(1) @Max(1440) int duration,
                      @NotBlank @Size(max=255) String reason) {}
    record Transition(@PositiveOrZero long version,@NotNull State state,@Size(max=255) String reason) {}
    record Assign(@PositiveOrZero long version,@Positive long userId,@NotBlank @Size(max=80) String role) {}
    record Revoke(@PositiveOrZero long version,@NotBlank @Size(max=255) String reason) {}
    record Event(String id,String type,Instant occurredAt,Instant recordedAt,String actor,JsonNode data) {}
    record Document(String id,String name,String type,int size,String actor,Instant recordedAt) {}
    record Download(String name,byte[] bytes) {}
}

final class SurgeryError extends RuntimeException {
    final int status;
    SurgeryError(int status,String message) {super(message);this.status=status;}
}
