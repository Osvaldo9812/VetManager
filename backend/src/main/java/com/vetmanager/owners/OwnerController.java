package com.vetmanager.owners;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.owners.OwnerDtos.Detail;
import com.vetmanager.owners.OwnerDtos.Input;
import com.vetmanager.owners.OwnerDtos.OwnerPage;
import com.vetmanager.owners.OwnerDtos.State;
import com.vetmanager.owners.OwnerDtos.Summary;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("mysql")
@RequestMapping(OwnerController.PATH)
class OwnerController {

    static final String PATH = "/api/v1/owners";
    private final OwnerService owners;

    OwnerController(OwnerService owners) {
        this.owners = owners;
    }

    @GetMapping
    OwnerPage list(@RequestParam(required = false) @Size(max = 120) String q,
            @RequestParam(defaultValue = "ACTIVE") State state,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate registeredFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate registeredTo,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return owners.list(q, state, registeredFrom, registeredTo, page, size);
    }

    @GetMapping("/{id}")
    Detail get(@PathVariable @Positive long id) {
        return owners.get(id);
    }

    @PostMapping
    ResponseEntity<Summary> create(@AuthenticationPrincipal Identity actor, @Valid @RequestBody Input body) {
        Summary owner = owners.create(Long.parseLong(actor.id()), body);
        return ResponseEntity.created(URI.create(PATH + "/" + owner.id())).body(owner);
    }

    @PutMapping("/{id}")
    Summary edit(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id, @Valid @RequestBody Input body) {
        return owners.edit(Long.parseLong(actor.id()), id, body);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> archive(@AuthenticationPrincipal Identity actor, @PathVariable @Positive long id) {
        owners.archive(Long.parseLong(actor.id()), id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(OwnerError.class)
    ResponseEntity<ProblemDetail> ownerError(OwnerError error, HttpServletRequest request) {
        ProblemDetail problem = ApiProblems.create(error.status, error.code, error.getMessage(), request);
        if (error.field != null) {
            problem.setProperty("errors", List.of(Map.of("field", error.field, "code", "VALOR_INVALIDO")));
        }
        return ResponseEntity.status(error.status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }
}
