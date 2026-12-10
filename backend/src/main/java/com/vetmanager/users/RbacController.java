package com.vetmanager.users;

import java.util.List;
import java.util.Set;

import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.security.AuthService.Identity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("mysql")
@RequestMapping("/api/v1")
class RbacController {

    private final RbacService service;

    RbacController(RbacService service) {
        this.service = service;
    }

    @GetMapping("/users")
    RbacService.Page users(@RequestParam(defaultValue = "0") @Min(0) @Max(100000) int page) {
        return service.users(page);
    }

    @GetMapping("/users/{id}")
    RbacService.User user(@PathVariable long id) {
        return service.user(id);
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    RbacService.User create(@AuthenticationPrincipal Identity actor, @Valid @RequestBody Account body) {
        return service.createUser(id(actor), body.login(), body.name(), body.password());
    }

    @PutMapping("/users/{id}")
    RbacService.User edit(@AuthenticationPrincipal Identity actor, @PathVariable long id,
            @Valid @RequestBody Account body) {
        return service.editUser(id(actor), id, body.login(), body.name(), body.password());
    }

    @PutMapping("/users/{id}/status")
    RbacService.User status(@AuthenticationPrincipal Identity actor, @PathVariable long id,
            @Valid @RequestBody Status body) {
        return service.setActive(id(actor), id, body.active());
    }

    @DeleteMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Identity actor, @PathVariable long id) {
        service.setActive(id(actor), id, false);
    }

    @PutMapping("/users/{id}/roles")
    RbacService.User roles(@AuthenticationPrincipal Identity actor, @PathVariable long id,
            @Valid @RequestBody Assignment body) {
        return service.assignRoles(id(actor), id, body.ids());
    }

    @GetMapping("/roles")
    List<RbacService.Role> roles() {
        return service.roles();
    }

    @GetMapping("/roles/{id}")
    RbacService.Role role(@PathVariable long id) {
        return service.role(id);
    }

    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    RbacService.Code createRole(@AuthenticationPrincipal Identity actor, @Valid @RequestBody Catalog body) {
        return service.saveCatalog(id(actor), true, null, body.code());
    }

    @PutMapping("/roles/{id}")
    RbacService.Code editRole(@AuthenticationPrincipal Identity actor, @PathVariable long id,
            @Valid @RequestBody Catalog body) {
        return service.saveCatalog(id(actor), true, id, body.code());
    }

    @DeleteMapping("/roles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteRole(@AuthenticationPrincipal Identity actor, @PathVariable long id) {
        service.deleteCatalog(id(actor), true, id);
    }

    @PutMapping("/roles/{id}/permissions")
    RbacService.Role rolePermissions(@AuthenticationPrincipal Identity actor, @PathVariable long id,
            @Valid @RequestBody Assignment body) {
        return service.assignPermissions(id(actor), id, body.ids());
    }

    @GetMapping("/permissions")
    List<RbacService.Code> permissions() {
        return service.permissions();
    }

    @GetMapping("/permissions/{id}")
    RbacService.Code permission(@PathVariable long id) {
        return service.permission(id);
    }

    @PostMapping("/permissions")
    @ResponseStatus(HttpStatus.CREATED)
    RbacService.Code createPermission(@AuthenticationPrincipal Identity actor, @Valid @RequestBody Catalog body) {
        return service.saveCatalog(id(actor), false, null, body.code());
    }

    @PutMapping("/permissions/{id}")
    RbacService.Code editPermission(@AuthenticationPrincipal Identity actor, @PathVariable long id,
            @Valid @RequestBody Catalog body) {
        return service.saveCatalog(id(actor), false, id, body.code());
    }

    @DeleteMapping("/permissions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deletePermission(@AuthenticationPrincipal Identity actor, @PathVariable long id) {
        service.deleteCatalog(id(actor), false, id);
    }

    @GetMapping("/audit")
    List<RbacService.Audit> audit() {
        return service.auditLog();
    }

    @ExceptionHandler(RbacError.class)
    ResponseEntity<ProblemDetail> rbacError(RbacError error, HttpServletRequest request) {
        return problem(error.status(), error.code(), error.getMessage(), request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> constraint(HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "RESTRICCION_RBAC",
                "El código o usuario ya existe, o el registro sigue asignado.", request);
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String message, HttpServletRequest request) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(ApiProblems.create(status, code, message, request));
    }

    private static long id(Identity identity) {
        return Long.parseLong(identity.id());
    }

    record Account(@NotBlank @Size(max = 80) String login, @NotBlank @Size(max = 255) String name,
                   @Size(max = 72) String password) {
        @Override
        public String toString() {
            return "Account[redacted]";
        }
    }

    record Status(@NotNull Boolean active) {}
    record Assignment(@NotNull @Size(max = 200) Set<@NotNull @Positive Long> ids) {}
    record Catalog(@NotNull @Pattern(regexp = "[A-Z][A-Z0-9_]{1,79}") String code) {}
}
