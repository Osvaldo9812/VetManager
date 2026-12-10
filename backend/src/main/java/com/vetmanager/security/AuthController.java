package com.vetmanager.security;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import com.vetmanager.common.web.ApiProblems;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("mysql")
@RequestMapping(AuthController.PATH)
class AuthController {

    static final String PATH = "/api/v1/auth";
    static final String REFRESH = "vet_refresh";
    private final AuthService auth;
    private final LoginThrottle throttle;

    AuthController(AuthService auth, LoginThrottle throttle) {
        this.auth = auth;
        this.throttle = throttle;
    }

    @GetMapping("/csrf")
    ResponseEntity<Map<String, String>> csrf(CsrfToken csrf) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("token", csrf.getToken()));
    }

    @PostMapping("/login")
    ResponseEntity<?> login(@Valid @RequestBody Login input,
            @CookieValue(name = REFRESH, required = false) String previousToken, HttpServletRequest request) {
        if (!throttle.allow(request.getRemoteAddr(), input.login())) {
            return ResponseEntity.status(429).header(HttpHeaders.RETRY_AFTER, "60").cacheControl(CacheControl.noStore())
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(ApiProblems.create(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADOS_INTENTOS",
                            "Espera un minuto antes de volver a intentar.", request));
        }
        return auth.login(input.login(), input.password(), previousToken).map(grant -> granted(grant, request))
                .<ResponseEntity<?>>map(response -> response)
                .orElseGet(() -> denied(request, "CREDENCIALES_INVALIDAS", "Credenciales inválidas.", false));
    }

    @PostMapping("/refresh")
    ResponseEntity<?> refresh(@CookieValue(name = REFRESH, required = false) String token, HttpServletRequest request) {
        return auth.refresh(token).map(grant -> granted(grant, request)).<ResponseEntity<?>>map(response -> response)
                .orElseGet(() -> denied(request, "SESION_INVALIDA", "La sesión expiró o fue revocada.", true));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = REFRESH, required = false) String token, HttpServletRequest request) {
        Long actor = auth.logout(token);
        if (actor != null) request.setAttribute(SecurityRequestFilter.ACTOR, actor);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    @GetMapping("/me")
    ResponseEntity<AuthService.Identity> me(@AuthenticationPrincipal AuthService.Identity identity) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(identity);
    }

    private ResponseEntity<Access> granted(AuthService.Grant grant, HttpServletRequest request) {
        request.setAttribute(SecurityRequestFilter.ACTOR, Long.valueOf(grant.user().id()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie(grant.refresh(), Duration.between(Instant.now(), grant.refreshExpiry())))
                .body(new Access(grant.access(), grant.expiresAt(), grant.user()));
    }

    private ResponseEntity<?> denied(HttpServletRequest request, String code, String message, boolean clearCookie) {
        var response = ResponseEntity.status(HttpStatus.UNAUTHORIZED).cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        if (clearCookie) {
            response.header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO));
        }
        return response.body(ApiProblems.create(HttpStatus.UNAUTHORIZED, code, message, request));
    }

    private String cookie(String value, Duration age) {
        return ResponseCookie.from(REFRESH, value).httpOnly(true).secure(true).sameSite("Strict")
                .path(PATH).maxAge(age.isNegative() ? Duration.ZERO : age).build().toString();
    }

    record Login(@NotBlank @Size(max = 80) String login, @NotBlank @Size(max = 72) String password) {
        @Override
        public String toString() {
            return "Login[redacted]";
        }
    }

    record Access(String accessToken, Instant expiresAt, AuthService.Identity user) {
        @Override
        public String toString() {
            return "Access[redacted]";
        }
    }
}
