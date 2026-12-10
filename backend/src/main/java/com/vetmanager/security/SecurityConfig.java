package com.vetmanager.security;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vetmanager.common.web.ApiProblems;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper mapper, Environment environment,
            ObjectProvider<SecurityAuditStore> audit, ObjectProvider<RequestRateLimiter> limiter, ObjectProvider<AccessTokens> tokens, ObjectProvider<AuthService> auth, ObjectProvider<com.vetmanager.branches.BranchFilter> branchFilter,
            @Value("${vet.auth.allowed-origins:}") String allowedOrigins) throws Exception {
        boolean mysql = environment.acceptsProfiles(Profiles.of("mysql"));
        var matchers = PathPatternRequestMatcher.withDefaults();
        var login = matchers.matcher(HttpMethod.POST, AuthController.PATH + "/login");
        var refresh = matchers.matcher(HttpMethod.POST, AuthController.PATH + "/refresh");
        var logout = matchers.matcher(HttpMethod.POST, AuthController.PATH + "/logout");
        AuthenticationEntryPoint unauthorized = (request, response, exception) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            writeProblem(mapper, request, response, HttpStatus.UNAUTHORIZED,
                    "AUTENTICACION_REQUERIDA", "Se requiere una sesión válida.");
        };
        http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .cors(cors -> cors.configurationSource(corsSource(allowedOrigins)))
                .authorizeHttpRequests(authorize -> {
                    authorize.requestMatchers(HttpMethod.GET, "/api/v1/health", "/api/v1/health/readiness").permitAll();
                    if (environment.acceptsProfiles(Profiles.of("dev"))) {
                        authorize.requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**",
                                "/swagger-ui.html", "/swagger-ui/**").permitAll();
                    }
                    if (mysql) {
                        authorize.requestMatchers(login, refresh, logout).permitAll();
                        authorize.requestMatchers(HttpMethod.GET, AuthController.PATH + "/csrf").permitAll();
                        authorize.requestMatchers(HttpMethod.GET, AuthController.PATH + "/me").authenticated();
                        authorize.requestMatchers(HttpMethod.GET,"/api/v1/notifications/context","/api/v1/notifications/unread-count","/api/v1/notifications/inbox","/api/v1/notifications/preferences").hasAuthority("NOTIFICATIONS_READ");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/notifications/*/read").hasAuthority("NOTIFICATIONS_READ");
                        authorize.requestMatchers(HttpMethod.PUT,"/api/v1/notifications/preferences/*/*").hasAuthority("NOTIFICATIONS_READ");
                        authorize.requestMatchers("/api/v1/notifications/rules/**","/api/v1/notifications/email-authorization","/api/v1/notifications/owners/**").hasAuthority("NOTIFICATIONS_CONFIG");
                        authorize.requestMatchers("/api/v1/notifications/follow-ups","/api/v1/notifications/follow-ups/**").hasAuthority("NOTIFICATIONS_FOLLOW_UP");
                        authorize.requestMatchers("/api/v1/notifications/history","/api/v1/notifications/*/attempts","/api/v1/notifications/*/retry","/api/v1/notifications/*/cancel","/api/v1/notifications/run").hasAuthority("NOTIFICATIONS_MANAGE");
                        authorize.requestMatchers("/api/v1/notifications/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET,"/api/v1/branches/context").authenticated();
                        authorize.requestMatchers("/api/v1/branches","/api/v1/branches/**").hasAuthority("BRANCH_MANAGE");
                        authorize.requestMatchers(HttpMethod.GET,"/api/v1/reports/expenses").hasAuthority("REPORT_FINANCE");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/reports/expenses","/api/v1/reports/expenses/*/reverse").hasAuthority("EXPENSE_WRITE");
                        authorize.requestMatchers(HttpMethod.GET,"/api/v1/reports/*/xlsx","/api/v1/reports/*/pdf").hasAuthority("REPORT_EXPORT");
                        authorize.requestMatchers(HttpMethod.GET,"/api/v1/reports/**").authenticated();
                        authorize.requestMatchers("/api/v1/reports/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/users", "/api/v1/users/*").hasAuthority("USERS_READ");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/users/*/roles").hasAuthority("USERS_ASSIGN");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/users").hasAuthority("USERS_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/users/*", "/api/v1/users/*/status").hasAuthority("USERS_WRITE");
                        authorize.requestMatchers(HttpMethod.DELETE, "/api/v1/users/*").hasAuthority("USERS_WRITE");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/roles", "/api/v1/roles/*").hasAuthority("ROLES_READ");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/roles/*/permissions").hasAuthority("ROLES_ASSIGN");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/roles").hasAuthority("ROLES_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/roles/*").hasAuthority("ROLES_WRITE");
                        authorize.requestMatchers(HttpMethod.DELETE, "/api/v1/roles/*").hasAuthority("ROLES_WRITE");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/permissions", "/api/v1/permissions/*").hasAuthority("PERMISSIONS_READ");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/permissions").hasAuthority("PERMISSIONS_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/permissions/*").hasAuthority("PERMISSIONS_WRITE");
                        authorize.requestMatchers(HttpMethod.DELETE, "/api/v1/permissions/*").hasAuthority("PERMISSIONS_WRITE");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/audit", "/api/v1/security-audit").hasAuthority("AUDIT_READ");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/owners", "/api/v1/owners/*")
                                .hasAuthority("OWNERS_READ");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/owners").hasAuthority("OWNERS_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/owners/*").hasAuthority("OWNERS_WRITE");
                        authorize.requestMatchers(HttpMethod.DELETE, "/api/v1/owners/*").hasAuthority("OWNERS_ARCHIVE");
                        authorize.requestMatchers(HttpMethod.GET,"/api/v1/billing/**").hasAuthority("BILLING_READ");
                        authorize.requestMatchers(HttpMethod.PUT,"/api/v1/billing/issuer").hasAuthority("BILLING_CONFIG");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/billing/invoices/*/stamp","/api/v1/billing/invoices/*/status").hasAuthority("BILLING_STAMP");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/billing/invoices/*/cancel").hasAuthority("BILLING_CANCEL");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/billing/clients","/api/v1/billing/invoices","/api/v1/billing/invoices/*/void").hasAuthority("BILLING_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT,"/api/v1/billing/clients/*").hasAuthority("BILLING_WRITE");
                        authorize.requestMatchers("/api/v1/billing/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET,"/api/v1/sales","/api/v1/sales/**").hasAuthority("SALE_READ");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/sales/*/checkout").hasAuthority("SALE_PAY");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/sales/*/refund").hasAuthority("SALE_REFUND");
                        authorize.requestMatchers(HttpMethod.PUT,"/api/v1/sales/products/*/price","/api/v1/sales/services/*").hasAuthority("SALE_CONFIG");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/sales/services").hasAuthority("SALE_CONFIG");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/sales","/api/v1/sales/*/cancel").hasAuthority("SALE_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT,"/api/v1/sales/*").hasAuthority("SALE_WRITE");
                        authorize.requestMatchers("/api/v1/sales/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET,"/api/v1/cash/**").hasAuthority("CASH_READ");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/cash/registers").hasAuthority("CASH_ADMIN");
                        authorize.requestMatchers(HttpMethod.PUT,"/api/v1/cash/registers/*","/api/v1/cash/methods/*").hasAuthority("CASH_ADMIN");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/cash/sessions/*/movements").hasAuthority("CASH_MOVE");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/cash/sessions","/api/v1/cash/sessions/*/close").hasAuthority("CASH_OPERATE");
                        authorize.requestMatchers("/api/v1/cash/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET,"/api/v1/purchases/**").hasAuthority("PURCHASE_READ");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/purchases/suppliers").hasAuthority("SUPPLIERS_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT,"/api/v1/purchases/suppliers/*").hasAuthority("SUPPLIERS_WRITE");
                        authorize.requestMatchers(HttpMethod.DELETE,"/api/v1/purchases/suppliers/*").hasAuthority("SUPPLIERS_WRITE");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/purchases/orders/*/receipts").hasAuthority("PURCHASE_RECEIVE");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/purchases/orders/*/returns").hasAuthority("PURCHASE_RETURN");
                        authorize.requestMatchers(HttpMethod.POST,"/api/v1/purchases/orders","/api/v1/purchases/orders/*/submit","/api/v1/purchases/orders/*/cancel").hasAuthority("PURCHASE_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT,"/api/v1/purchases/orders/*").hasAuthority("PURCHASE_WRITE");
                        authorize.requestMatchers("/api/v1/purchases/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/inventory/reports/stock.csv").hasAuthority("INVENTORY_EXPORT");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/inventory/**").hasAuthority("INVENTORY_READ");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/inventory/entries", "/api/v1/inventory/out").hasAuthority("INVENTORY_MOVE");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/inventory/adjustments").hasAuthority("INVENTORY_ADJUST");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/inventory/products", "/api/v1/inventory/categories",
                                "/api/v1/inventory/presentations", "/api/v1/inventory/suppliers", "/api/v1/inventory/batches").hasAuthority("INVENTORY_CATALOG");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/inventory/products/*", "/api/v1/inventory/suppliers/*").hasAuthority("INVENTORY_CATALOG");
                        authorize.requestMatchers("/api/v1/inventory/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/laboratory/context").hasAnyAuthority("LAB_READ","LAB_CONFIG");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/laboratory/catalog/**").hasAuthority("LAB_CONFIG");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/laboratory/orders", "/api/v1/laboratory/orders/**").hasAuthority("LAB_READ");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/laboratory/orders").hasAuthority("LAB_REQUEST");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/laboratory/orders/*/status").hasAnyAuthority("LAB_PROCESS","LAB_REQUEST");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/laboratory/orders/*/samples", "/api/v1/laboratory/orders/*/results").hasAuthority("LAB_PROCESS");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/laboratory/orders/*/reviews").hasAuthority("LAB_REVIEW");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/laboratory/orders/*/documents").hasAnyAuthority("LAB_PROCESS","LAB_REQUEST");
                        authorize.requestMatchers("/api/v1/laboratory/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/surgeries", "/api/v1/surgeries/**")
                                .hasAuthority("SURGERY_READ");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/surgeries/*/postoperative", "/api/v1/surgeries/*/documents")
                                .hasAuthority("SURGERY_CARE");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/surgeries", "/api/v1/surgeries/*/team",
                                "/api/v1/surgeries/*/preoperative", "/api/v1/surgeries/*/anesthesia", "/api/v1/surgeries/*/reports")
                                .hasAuthority("SURGERY_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/surgeries/*/schedule", "/api/v1/surgeries/*/status",
                                "/api/v1/surgeries/*/team/*/revoke").hasAuthority("SURGERY_WRITE");
                        authorize.requestMatchers("/api/v1/surgeries/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/hospitalizations/context")
                                .hasAnyAuthority("HOSPITALIZATION_READ","HOSPITALIZATION_WRITE","HOSPITALIZATION_CARE","HOSPITALIZATION_CONFIG");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/hospitalizations/kennels")
                                .hasAuthority("HOSPITALIZATION_CONFIG");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/hospitalizations/kennels/*/status")
                                .hasAuthority("HOSPITALIZATION_CONFIG");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/hospitalizations", "/api/v1/hospitalizations/*")
                                .hasAuthority("HOSPITALIZATION_READ");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/hospitalizations/*/monitoring",
                                "/api/v1/hospitalizations/*/feeding", "/api/v1/hospitalizations/*/medication")
                                .hasAuthority("HOSPITALIZATION_CARE");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/hospitalizations", "/api/v1/hospitalizations/*/discharge")
                                .hasAuthority("HOSPITALIZATION_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/hospitalizations/*/kennel")
                                .hasAuthority("HOSPITALIZATION_WRITE");
                        authorize.requestMatchers("/api/v1/hospitalizations/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/prescriptions/context")
                                .hasAnyAuthority("PRESCRIPTION_READ","PRESCRIPTION_WRITE","PRESCRIPTION_CONFIG");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/prescriptions", "/api/v1/prescriptions/**")
                                .hasAuthority("PRESCRIPTION_READ");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/prescriptions/settings").hasAuthority("PRESCRIPTION_CONFIG");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/prescriptions/profile").hasAuthority("PRESCRIPTION_WRITE");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/prescriptions", "/api/v1/prescriptions/*/corrections")
                                .hasAuthority("PRESCRIPTION_WRITE");
                        authorize.requestMatchers("/api/v1/prescriptions/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/preventive/catalog")
                                .hasAnyAuthority("PREVENTIVE_READ", "PREVENTIVE_WRITE", "PREVENTIVE_CONFIG");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/preventive/**").hasAuthority("PREVENTIVE_READ");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/preventive/catalog/**").hasAuthority("PREVENTIVE_CONFIG");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/preventive/applications").hasAuthority("PREVENTIVE_WRITE");
                        authorize.requestMatchers("/api/v1/preventive/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/consultations/catalog")
                                .hasAnyAuthority("CONSULTATION_WRITE", "CONSULTATION_MEASURE", "CONSULTATION_CONFIG");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/consultations", "/api/v1/consultations/*")
                                .hasAnyAuthority("CONSULTATION_WRITE", "CONSULTATION_MEASURE");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/consultations/catalog/*")
                                .hasAuthority("CONSULTATION_CONFIG");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/consultations/*/measurements")
                                .hasAnyAuthority("CONSULTATION_WRITE", "CONSULTATION_MEASURE");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/consultations/*").hasAuthority("CONSULTATION_WRITE");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/consultations", "/api/v1/consultations/*/close",
                                "/api/v1/consultations/*/amendments").hasAuthority("CONSULTATION_WRITE");
                        authorize.requestMatchers("/api/v1/consultations/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/medical-records/**").hasAuthority("MEDICAL_READ");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/medical-records/**").hasAuthority("MEDICAL_WRITE");
                        authorize.requestMatchers("/api/v1/medical-records/**").denyAll();
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/pets/owners").hasAuthority("PETS_READ");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/pets", "/api/v1/pets/**")
                                .hasAnyAuthority("PETS_READ", "PETS_READ_ASSIGNED");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/pets").hasAuthority("PETS_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/pets/*", "/api/v1/pets/*/photo").hasAuthority("PETS_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/pets/*/clinical").hasAuthority("PETS_CLINICAL");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/pets/*/weights").hasAuthority("PETS_MEASURE");
                        authorize.requestMatchers(HttpMethod.DELETE, "/api/v1/pets/*").hasAuthority("PETS_ARCHIVE");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/appointments/settings/**",
                                "/api/v1/appointments/settings").hasAuthority("AGENDA_CONFIG");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/appointments/settings/*")
                                .hasAuthority("AGENDA_CONFIG");
                        authorize.requestMatchers(HttpMethod.GET, "/api/v1/appointments", "/api/v1/appointments/**")
                                .hasAuthority("AGENDA_READ");
                        authorize.requestMatchers(HttpMethod.POST, "/api/v1/appointments").hasAuthority("AGENDA_WRITE");
                        authorize.requestMatchers(HttpMethod.PUT, "/api/v1/appointments/*/schedule", "/api/v1/appointments/*/status")
                                .hasAuthority("AGENDA_WRITE");
                    }
                    authorize.anyRequest().denyAll();
                })
                .exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler((request, response, exception) ->
                                writeProblem(mapper, request, response, HttpStatus.FORBIDDEN,
                                        "ACCESO_DENEGADO", "No tienes permiso para realizar esta operación.")));
        if (!environment.acceptsProfiles(Profiles.of("dev"))) {
            http.headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'; base-uri 'none'")));
        }
        if (mysql) {
            http.addFilterBefore(new SecurityRequestFilter(audit.getObject(), limiter.getObject(), mapper), org.springframework.web.filter.CorsFilter.class);
            http.addFilterAfter(branchFilter.getObject(), org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter.class);
            var csrfTokens = new CookieCsrfTokenRepository();
            csrfTokens.setCookieName("vet_csrf");
            csrfTokens.setCookieCustomizer(cookie -> cookie.secure(true).httpOnly(true)
                    .sameSite("Strict").path(AuthController.PATH));
            http.csrf(csrf -> csrf.csrfTokenRepository(csrfTokens)
                    .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                    .requireCsrfProtectionMatcher(new OrRequestMatcher(login, refresh, logout)));
            http.oauth2ResourceServer(resource -> resource.authenticationEntryPoint(unauthorized)
                    .jwt(jwt -> jwt.decoder(tokens.getObject()::decode).jwtAuthenticationConverter(token -> {
                        long userId = positiveId(token.getSubject());
                        long sessionId = positiveId(token.getClaimAsString("sid"));
                        var identity = auth.getObject().authenticate(userId, sessionId)
                                .orElseThrow(() -> new InvalidBearerTokenException("Sesión inválida."));
                        var authorities = identity.permissions().stream().map(SimpleGrantedAuthority::new).toList();
                        return UsernamePasswordAuthenticationToken.authenticated(identity, null, authorities);
                    })));
        }
        return http.build();
    }

    private static long positiveId(String value) {
        try {
            long id = Long.parseLong(value);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // Invalid claims follow the standard unauthorized response.
        }
        throw new InvalidBearerTokenException("Identidad JWT inválida.");
    }

    private static UrlBasedCorsConfigurationSource corsSource(String allowedOrigins) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(Arrays.stream(allowedOrigins.split(",")).map(String::strip)
                .filter(origin -> !origin.isEmpty()).toList());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, "X-XSRF-TOKEN", "X-Branch-Id"));
        cors.setExposedHeaders(List.of("X-Trace-Id"));
        cors.setAllowCredentials(true);
        cors.validateAllowCredentials();
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }

    private void writeProblem(ObjectMapper mapper, HttpServletRequest request, HttpServletResponse response,
            HttpStatus status, String code, String detail) throws IOException {
        response.setStatus(status.value());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), ApiProblems.create(status, code, detail, request));
    }
}
