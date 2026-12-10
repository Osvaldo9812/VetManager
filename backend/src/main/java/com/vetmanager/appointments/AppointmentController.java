package com.vetmanager.appointments;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import com.vetmanager.appointments.AppointmentDtos.*;
import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.security.AuthService.Identity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("mysql")
@RequestMapping("/api/v1/appointments")
class AppointmentController {
    private final AppointmentService service;
    private final AppointmentQueries queries;

    AppointmentController(AppointmentService service, AppointmentQueries queries) {
        this.service = service;
        this.queries = queries;
    }

    @GetMapping
    Calendar calendar(@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate until,
            @RequestParam(required=false) @Positive Long vetId) {
        return service.calendar(from, until, vetId);
    }

    @GetMapping("/upcoming")
    Calendar upcoming(@RequestParam(required=false) @Positive Long vetId) {
        return service.upcoming(vetId);
    }

    @GetMapping("/availability")
    Availability availability(@RequestParam @Positive long vetId,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam @Min(5) @Max(480) int duration, @RequestParam(required=false) @Positive Long excludeId) {
        return service.availability(vetId, date, duration, excludeId);
    }

    @GetMapping("/vets")
    List<Option> vets() { return queries.vets(); }

    @GetMapping("/owners")
    List<Option> owners(@RequestParam(required=false) @Size(max=120) String q) { return queries.owners(q); }

    @GetMapping("/pets")
    List<Option> pets(@RequestParam @Positive long ownerId) { return queries.pets(ownerId); }

    @GetMapping("/{id}")
    Detail detail(@PathVariable @Positive long id) { return service.get(id); }

    @PostMapping
    ResponseEntity<Row> create(@AuthenticationPrincipal Identity actor, @Valid @RequestBody Create input) {
        Row row = service.create(actorId(actor), input);
        return ResponseEntity.created(URI.create("/api/v1/appointments/" + row.id())).body(row);
    }

    @PutMapping("/{id}/schedule")
    Row reschedule(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id,
                   @Valid @RequestBody Reschedule input) {
        return service.reschedule(actorId(actor), id, input);
    }

    @PutMapping("/{id}/status")
    Row status(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id,
               @Valid @RequestBody Transition input) {
        return service.status(actorId(actor), id, input);
    }

    @GetMapping("/settings")
    List<Option> settings() { return queries.eligibleUsers(); }

    @GetMapping("/settings/{userId}")
    Schedule schedule(@PathVariable @Positive long userId) { return service.schedule(userId); }

    @PutMapping("/settings/{userId}")
    Schedule configure(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long userId,
                       @Valid @RequestBody ScheduleInput input) {
        return service.configure(actorId(actor), userId, input);
    }

    @ExceptionHandler(AgendaError.class)
    ResponseEntity<ProblemDetail> error(AgendaError error, HttpServletRequest request) {
        return ResponseEntity.status(error.status).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(ApiProblems.create(error.status, error.code, error.getMessage(), request));
    }

    private static long actorId(Identity actor) { return Long.parseLong(actor.id()); }
}
