package com.vetmanager.security;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.vetmanager.users.persistence.UserAccount;
import com.vetmanager.users.persistence.UserAccountRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("mysql")
@Testcontainers
class AuthenticationIT {

    private static final String PATH = "/api/v1/auth";
    private static final byte[] KEY = new SecureRandom().generateSeed(32);

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("vetmanager_auth_it")
            .withUsername("auth_it")
            .withPassword(UUID.randomUUID().toString());

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        com.vetmanager.testing.IsolatedDatabase.configure(registry,MYSQL);
        registry.add("VET_DB_URL", MYSQL::getJdbcUrl);
        registry.add("VET_DB_USER", MYSQL::getUsername);
        registry.add("VET_DB_PASSWORD", MYSQL::getPassword);
        registry.add("VET_JWT_KEY", () -> Base64.getEncoder().encodeToString(KEY));
        registry.add("VET_AUTH_ALLOWED_ORIGINS", () -> "https://vet.example.test");
        registry.add("vet.agenda.zone", () -> "America/Mexico_City");
    }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private UserAccountRepository accounts;
    @Autowired private PasswordEncoder passwords;
    @Autowired private JdbcTemplate jdbc;

    private String login;
    private String password;

    @BeforeEach
    void createAccount() {
        login = UUID.randomUUID().toString();
        password = UUID.randomUUID().toString();
        accounts.saveAndFlush(new UserAccount(login, "Cuenta de prueba", passwords.encode(password)));
    }

    @Test
    void absentOwnerAndPatientCannotLeaveOrphanClinicalData()throws Exception{
        String token=access(signIn());long actor=jdbc.queryForObject("SELECT id FROM usuario WHERE login=?",Long.class,login);
        jdbc.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo IN ('RECEPTIONIST','VETERINARIAN')",actor);
        jdbc.update("INSERT INTO veterinario(usuario_id,activo) VALUES (?,TRUE)",actor);long vet=jdbc.queryForObject("SELECT id FROM veterinario WHERE usuario_id=?",Long.class,actor);
        long species=jdbc.queryForObject("SELECT id FROM especie WHERE nombre='Perro'",Long.class);String name="Paciente-"+UUID.randomUUID();
        mvc.perform(post("/api/v1/pets").header(HttpHeaders.AUTHORIZATION,"Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("name",name,"ownerId","9223372036854775807","speciesId",species,"sex","UNKNOWN","birthPrecision","DESCONOCIDA")))).andExpect(status().isUnprocessableEntity());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mascota WHERE nombre=?",Integer.class,name)).isZero();
        mvc.perform(post("/api/v1/consultations").header(HttpHeaders.AUTHORIZATION,"Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("petId","9223372036854775807","vetId",vet,"reason",name)))).andExpect(status().isUnprocessableEntity());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM consulta WHERE motivo=?",Integer.class,name)).isZero();
    }

    @Test
    void signsInAndProtectsEndpoints() throws Exception {
        mvc.perform(get(PATH + "/me")).andExpect(status().isUnauthorized());
        MvcResult grant = signIn();
        String cookie = grant.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(cookie).contains("HttpOnly", "Secure", "SameSite=Strict", "Path=" + PATH);
        String token = access(grant);
        mvc.perform(get(PATH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Cuenta de prueba"));
        mvc.perform(get("/api/v1/pets").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESO_DENEGADO"));
    }

    @Test
    void rejectsWrongPasswordAndInactiveAccount() throws Exception {
        mvc.perform(loginRequest("incorrecta")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("CREDENCIALES_INVALIDAS"));
        jdbc.update("UPDATE usuario SET desactivado_en = CURRENT_TIMESTAMP(6) WHERE login = ?", login);
        mvc.perform(loginRequest(password)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("CREDENCIALES_INVALIDAS"));
    }

    @Test
    void rejectsExpiredTokenAndImmediatelyRejectsDisabledUser() throws Exception {
        String access = access(signIn());
        SignedJWT original = SignedJWT.parse(access);
        Instant now = Instant.now();
        SignedJWT expired = new SignedJWT(original.getHeader(), new JWTClaimsSet.Builder(original.getJWTClaimsSet())
                .issueTime(Date.from(now.minusSeconds(20))).expirationTime(Date.from(now.minusSeconds(10))).build());
        expired.sign(new MACSigner(KEY));
        mvc.perform(get(PATH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired.serialize()))
                .andExpect(status().isUnauthorized());
        jdbc.update("UPDATE usuario SET desactivado_en = CURRENT_TIMESTAMP(6) WHERE login = ?", login);
        mvc.perform(get(PATH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rotatesRefreshAndRevokesFamilyOnReplay() throws Exception {
        String original = cookieValue(signIn(), "vet_refresh");
        MvcResult rotated = mvc.perform(csrfPost("/refresh").cookie(new Cookie("vet_refresh", original)))
                .andExpect(status().isOk()).andReturn();
        String replacement = cookieValue(rotated, "vet_refresh");
        assertThat(replacement).isNotEqualTo(original);
        mvc.perform(csrfPost("/refresh").cookie(new Cookie("vet_refresh", original)))
                .andExpect(status().isUnauthorized());
        mvc.perform(csrfPost("/refresh").cookie(new Cookie("vet_refresh", replacement)))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(PATH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access(rotated)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesRefreshAndCurrentAccess() throws Exception {
        MvcResult grant = signIn();
        Cookie refresh = new Cookie("vet_refresh", cookieValue(grant, "vet_refresh"));
        mvc.perform(csrfPost("/logout").cookie(refresh)).andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")));
        mvc.perform(get(PATH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access(grant)))
                .andExpect(status().isUnauthorized());
        mvc.perform(csrfPost("/refresh").cookie(refresh)).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsMissingCsrfAndUntrustedOrigin() throws Exception {
        mvc.perform(post(PATH + "/logout")).andExpect(status().isForbidden());
        mvc.perform(options(PATH + "/login").header("Origin", "https://evil.example.test")
                .header("Access-Control-Request-Method", "POST")).andExpect(status().isForbidden());
        mvc.perform(options(PATH + "/login").header("Origin", "https://vet.example.test")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type,x-xsrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://vet.example.test"));
    }

    private MvcResult signIn() throws Exception {
        return mvc.perform(loginRequest(password)).andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").doesNotExist()).andReturn();
    }

    @Test
    void enforcesRbacLiveAndAuditsAdministration() throws Exception {
        String users = "/api/v1/users";
        mvc.perform(get(users)).andExpect(status().isUnauthorized());
        String adminAccess = access(signIn());
        mvc.perform(get(users).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess))
                .andExpect(status().isForbidden());
        long actor = jdbc.queryForObject("SELECT id FROM usuario WHERE login = ?", Long.class, login);
        jdbc.update("INSERT INTO usuario_rol (usuario_id, rol_id) SELECT ?, id FROM rol WHERE codigo = 'ADMIN'", actor);
        String adminRole = jdbc.queryForObject("SELECT id FROM rol WHERE codigo = 'ADMIN'", String.class);
        String assign = jdbc.queryForObject("SELECT id FROM permiso WHERE codigo = 'USERS_ASSIGN'", String.class);

        mvc.perform(delete(users + "/" + actor).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess))
                .andExpect(status().isConflict());
        mvc.perform(put(users + "/" + actor + "/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[]}")).andExpect(status().isConflict());

        String childLogin = "rbac-" + UUID.randomUUID();
        String childPassword = UUID.randomUUID().toString();
        String child = createResource(users, Map.of("login", childLogin, "name", "Persona de prueba", "password", childPassword), adminAccess);
        String role = createResource("/api/v1/roles", Map.of("code", "RBAC_TEST"), adminAccess);
        String permission = createResource("/api/v1/permissions", Map.of("code", "RBAC_TEST_READ"), adminAccess);
        mvc.perform(put("/api/v1/permissions/" + permission).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"RBAC_TEST_EDIT\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/roles/" + role + "/permissions").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("ids", java.util.List.of(assign, permission)))))
                .andExpect(status().isOk());
        mvc.perform(put(users + "/" + child + "/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("ids", java.util.List.of(role)))))
                .andExpect(status().isOk());

        String childAccess = access(mvc.perform(csrfPost("/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("login", childLogin, "password", childPassword))))
                .andExpect(status().isOk()).andReturn());
        mvc.perform(put(users + "/" + child + "/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + childAccess)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("ids", java.util.List.of(adminRole)))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/audit").header(HttpHeaders.AUTHORIZATION, "Bearer " + childAccess))
                .andExpect(status().isForbidden());
        mvc.perform(delete(users + "/" + child).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess))
                .andExpect(status().isNoContent());
        mvc.perform(put(users + "/" + child + "/status").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                .contentType(MediaType.APPLICATION_JSON).content("{\"active\":true}")).andExpect(status().isOk());
        mvc.perform(get(PATH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + childAccess))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/audit").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].action").value("ACTIVAR"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM auditoria_evento WHERE actor_id = ?", Long.class, actor))
                .isGreaterThanOrEqualTo(8);
    }

    private String createResource(String path, Map<String, String> body, String token) throws Exception {
        MvcResult result = mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void managesOwnersWithSharedContactsAndPreservesPetHistory() throws Exception {
        String path = "/api/v1/owners";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        String bearer = "Bearer " + access(signIn());
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isForbidden());
        jdbc.update("""
                INSERT INTO usuario_rol (usuario_id, rol_id)
                SELECT u.id, r.id FROM usuario u CROSS JOIN rol r WHERE u.login = ? AND r.codigo = 'RECEPTIONIST'
                """, login);
        String first = createResource(path, Map.of("firstName", "Ágata", "lastName", "Prueba",
                "phone", "+52 (55) 1234-5678", "email", "contacto@example.test"), bearer.substring(7));
        mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"Otra\",\"lastName\":\"Persona\",\"phone\":\"525512345678\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("POSIBLE_DUPLICADO"));
        mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"Otra\",\"lastName\":\"Persona\",\"phone\":\"525512345678\",\"confirmDuplicate\":true}"))
                .andExpect(status().isCreated());
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer).param("q", "(55) 1234").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1));
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer).param("q", "agata"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        mvc.perform(put(path + "/" + first).header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"Ágata\",\"lastName\":\"Prueba\",\"phone\":\"525512345678\",\"email\":\"contacto@example.test\",\"emergencyName\":\"Contacto\",\"emergencyPhone\":\"123\"}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.errors[0].field").value("emergencyPhone"));
        mvc.perform(put(path + "/" + first).header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"Ágata\",\"lastName\":\"Prueba\",\"phone\":\"525512345678\",\"email\":\"contacto@example.test\",\"address\":\"Dirección ficticia\",\"emergencyName\":\"Contacto\",\"emergencyPhone\":\"5512345678\"}"))
                .andExpect(status().isOk());

        jdbc.update("INSERT INTO especie (nombre, activo) VALUES ('Especie de prueba', 1)");
        for (String code : new String[] {"TEST-01", "TEST-02"}) {
            jdbc.update("""
                    INSERT INTO mascota (codigo, nombre, especie_id, precision_nacimiento)
                    SELECT ?, 'Mascota de prueba', id, 'DESCONOCIDA' FROM especie WHERE nombre = 'Especie de prueba'
                    """, code);
            jdbc.update("""
                    INSERT INTO responsabilidad (mascota_id, propietario_id, desde)
                    SELECT id, ?, '2025-01-01 00:00:00' FROM mascota WHERE codigo = ?
                    """, Long.parseLong(first), code);
        }
        mvc.perform(delete(path + "/" + first).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RESPONSABILIDADES_VIGENTES"));
        jdbc.update("UPDATE responsabilidad SET hasta = UTC_TIMESTAMP(6) WHERE propietario_id = ?", Long.parseLong(first));
        mvc.perform(delete(path + "/" + first).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isNoContent());
        mvc.perform(delete(path + "/" + first).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isNoContent());
        mvc.perform(get(path + "/" + first).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.owner.active").value(false))
                .andExpect(jsonPath("$.pets.length()").value(2)).andExpect(jsonPath("$.pets[0].until").isNotEmpty());
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer).param("state", "ARCHIVED")
                .param("registeredFrom", "2020-01-01").param("registeredTo", "2099-12-31"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer).param("q", "525512345678"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
    }

    private MockHttpServletRequestBuilder loginRequest(String candidate) throws Exception {
        return csrfPost("/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("login", login, "password", candidate)));
    }

    private MockHttpServletRequestBuilder csrfPost(String path) throws Exception {
        MvcResult csrf = mvc.perform(get(PATH + "/csrf")).andExpect(status().isOk()).andReturn();
        String token = json.readTree(csrf.getResponse().getContentAsString()).get("token").asText();
        return post(PATH + path).cookie(new Cookie("vet_csrf", cookieValue(csrf, "vet_csrf")))
                .header("X-XSRF-TOKEN", token);
    }

    private String access(MvcResult response) throws Exception {
        return json.readTree(response.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void protectsAvailabilityAndSerializesConcurrentReservations() throws Exception {
        String token = access(signIn());
        String bearer = "Bearer " + token;
        String path = "/api/v1/appointments";
        mvc.perform(get(path + "/upcoming")).andExpect(status().isUnauthorized());
        mvc.perform(get(path + "/upcoming").header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isForbidden());
        long actor = jdbc.queryForObject("SELECT id FROM usuario WHERE login = ?", Long.class, login);
        jdbc.update("""
                INSERT INTO usuario_rol (usuario_id, rol_id)
                SELECT ?, id FROM rol WHERE codigo IN ('ADMIN','RECEPTIONIST','VETERINARIAN')
                """, actor);
        String owner = createResource("/api/v1/owners", Map.of("firstName", "Responsable", "lastName", "Agenda"), token);
        String species = jdbc.queryForObject("SELECT id FROM especie WHERE nombre = 'Perro'", String.class);
        String pet = createResource("/api/v1/pets", Map.of("name", "Paciente agenda", "speciesId", species,
                "ownerId", owner, "sex", "UNKNOWN", "birthPrecision", "DESCONOCIDA"), token);
        var date = java.time.LocalDate.now(java.time.ZoneId.of("America/Mexico_City")).plusDays(2);
        mvc.perform(put(path + "/settings/" + actor).header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                    "windows", java.util.List.of(Map.of("day", date.getDayOfWeek().getValue(), "start", "09:00", "end", "12:00")),
                    "blocks", java.util.List.of(Map.of("date", date.toString(), "start", "10:30", "end", "11:00", "reason", "Descanso"))))))
                .andExpect(status().isOk());
        jdbc.update("DELETE FROM usuario_rol WHERE usuario_id = ? AND rol_id = (SELECT id FROM rol WHERE codigo = 'ADMIN')", actor);
        String vet = jdbc.queryForObject("SELECT id FROM veterinario WHERE usuario_id = ?", String.class, actor);
        mvc.perform(get(path + "/availability").header(HttpHeaders.AUTHORIZATION, bearer)
                .param("vetId", vet).param("date", date.toString()).param("duration", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.times", org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.startsWith("09:00"))))
                .andExpect(jsonPath("$.times", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.startsWith("10:30")))));
        String past = appointmentBody(owner, pet, vet, date.minusDays(7).toString(), "09:00");
        mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON).content(past))
                .andExpect(status().isUnprocessableEntity());
        String blocked = appointmentBody(owner, pet, vet, date.toString(), "10:30");
        mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON).content(blocked))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FUERA_DE_DISPONIBILIDAD"));
        String request = appointmentBody(owner, pet, vet, date.toString(), "09:00");
        var gate = new java.util.concurrent.CyclicBarrier(2);
        String id;
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<MvcResult> reserve = () -> {
                gate.await(10, java.util.concurrent.TimeUnit.SECONDS);
                return mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(request)).andReturn();
            };
            var left = executor.submit(reserve);
            var right = executor.submit(reserve);
            var a = left.get(30, java.util.concurrent.TimeUnit.SECONDS);
            var b = right.get(30, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(java.util.List.of(a.getResponse().getStatus(), b.getResponse().getStatus())).containsExactlyInAnyOrder(201, 409);
            var winner = a.getResponse().getStatus() == 201 ? a : b;
            var loser = a.getResponse().getStatus() == 409 ? a : b;
            assertThat(json.readTree(loser.getResponse().getContentAsString()).get("code").asText()).isEqualTo("CITA_SOLAPADA");
            id = json.readTree(winner.getResponse().getContentAsString()).get("id").asText();
        }
        mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                .content(appointmentBody(owner, pet, vet, date.toString(), "09:30"))).andExpect(status().isCreated());
        mvc.perform(put(path + "/" + id + "/schedule").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(rescheduleBody(vet, date.toString(), "09:30")))
                .andExpect(status().isConflict());
        mvc.perform(get(path + "/" + id).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.appointment.time", org.hamcrest.Matchers.startsWith("09:00")));
        mvc.perform(put(path + "/" + id + "/schedule").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(rescheduleBody(vet, date.toString(), "11:00")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.time", org.hamcrest.Matchers.startsWith("11:00")));
        mvc.perform(put(path + "/" + id + "/status").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(put(path + "/" + id + "/status").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\",\"reason\":\"Solicitud del responsable\"}"))
                .andExpect(status().isOk());
        mvc.perform(get(path + "/" + id).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.appointment.status").value("CANCELLED"))
                .andExpect(jsonPath("$.history.length()").value(3))
                .andExpect(jsonPath("$.history[1].type").value("RESCHEDULED"))
                .andExpect(jsonPath("$.history[0].actor").value("Cuenta de prueba"));
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer)
                .param("from", date.toString()).param("until", date.plusDays(1).toString()).param("vetId", vet))
                .andExpect(status().isOk()).andExpect(jsonPath("$.appointments.length()").value(2));
    }

    private String appointmentBody(String owner, String pet, String vet, String date, String time) throws Exception {
        return json.writeValueAsString(Map.of("ownerId", owner, "petId", pet, "reason", "Control de prueba",
                "slot", Map.of("vetId", vet, "date", date, "time", time, "duration", 30)));
    }

    private String rescheduleBody(String vet, String date, String time) throws Exception {
        return json.writeValueAsString(Map.of("reason", "Cambio de horario",
                "slot", Map.of("vetId", vet, "date", date, "time", time, "duration", 30)));
    }

    @Test
    void managesPatientIdentityAndLimitsClinicalHistoryToAssignedStaff() throws Exception {
        String access = access(signIn());
        String bearer = "Bearer " + access;
        String path = "/api/v1/pets";
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isForbidden());
        long actor = jdbc.queryForObject("SELECT id FROM usuario WHERE login = ?", Long.class, login);
        jdbc.update("""
                INSERT INTO usuario_rol (usuario_id, rol_id)
                SELECT ?, id FROM rol WHERE codigo IN ('RECEPTIONIST','VETERINARIAN')
                """, actor);
        String first = createResource("/api/v1/owners", Map.of("firstName", "Responsable", "lastName", "Primero"), access);
        String second = createResource("/api/v1/owners", Map.of("firstName", "Responsable", "lastName", "Segundo"), access);
        long dog = jdbc.queryForObject("SELECT id FROM especie WHERE nombre = 'Perro'", Long.class);
        long catBreed = jdbc.queryForObject("SELECT id FROM raza WHERE nombre = 'Siamés'", Long.class);
        var body = new java.util.HashMap<String, Object>(Map.of("name", "Paciente de prueba", "speciesId", dog,
                "sex", "FEMALE", "birthDate", "2020-01-01", "birthPrecision", "EXACTA",
                "ownerId", first, "microchip", "000123456789012"));
        body.put("breedId", catBreed);
        mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isUnprocessableEntity());
        body.remove("breedId");
        body.put("initialWeight", Map.of("kg", 4.25, "measuredAt", "2025-01-01T12:00:00Z", "context", "Registro"));
        String pet = json.readTree(mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
        String detail = path + "/" + pet;
        String medical = "/api/v1/medical-records/" + pet;
        mvc.perform(get(medical)).andExpect(status().isUnauthorized());
        mvc.perform(get(medical).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isForbidden());
        mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MICROCHIP_DUPLICADO"));
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer).param("q", "Paciente")
                .param("ownerId", first).param("speciesId", Long.toString(dog)).param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get(detail).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.microchip").value("000123456789012")).andExpect(jsonPath("$.clinical").doesNotExist());
        mvc.perform(put(detail + "/clinical").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"allergies\":\"Ejemplo\"}"))
                .andExpect(status().isForbidden());
        var png = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", png);
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, detail + "/photo")
                .file(new org.springframework.mock.web.MockMultipartFile("file", "pet.png", "image/png", png.toByteArray()))
                .header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isNoContent());
        mvc.perform(get(detail + "/photo").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/jpeg"));

        jdbc.update("INSERT INTO veterinario (usuario_id, activo) VALUES (?, TRUE)", actor);
        jdbc.update("""
                INSERT INTO consulta (expediente_id, mascota_id, veterinario_id, motivo)
                SELECT e.id, e.mascota_id, v.id, 'Consulta de prueba'
                FROM expediente e CROSS JOIN veterinario v WHERE e.mascota_id = ? AND v.usuario_id = ?
                """, Long.parseLong(pet), actor);
        jdbc.update("INSERT INTO producto (sku,nombre,unidad,minimo,control_lote,requiere_receta) VALUES ('TEST-V','Vacuna de prueba','dosis',0,1,0)");
        jdbc.update("INSERT INTO lote (producto_id,codigo,tipo) SELECT id,'LOTE-TEST','EXTERNO' FROM producto WHERE sku='TEST-V'");
        jdbc.update("""
                INSERT INTO aplicacion (consulta_id,producto_id,lote_id,veterinario_id,tipo,origen,aplicado_en)
                SELECT c.id,l.producto_id,l.id,c.veterinario_id,'VACUNA','EXTERNO',UTC_TIMESTAMP(6)
                FROM consulta c CROSS JOIN lote l WHERE c.mascota_id=? AND l.codigo='LOTE-TEST'
                """, Long.parseLong(pet));
        mvc.perform(put(detail + "/clinical").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"allergies\":\"Ejemplo\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(post(detail + "/weights").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"kg\":5.25,\"measuredAt\":\"2025-02-01T12:00:00Z\",\"context\":\"Revisión\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get(detail).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.clinical.consultations[0].reason").value("Consulta de prueba"))
                .andExpect(jsonPath("$.clinical.vaccines[0].batch").value("LOTE-TEST"))
                .andExpect(jsonPath("$.weights.length()").value(2))
                .andExpect(jsonPath("$.weights[0].context").value("Revisión"));
        String note = json.writeValueAsString(Map.of("kind", "DIAGNOSIS", "title", "Nota inicial",
                "content", "Observación de prueba", "occurredAt", "2025-02-01T12:00:00Z"));
        mvc.perform(post(medical + "/history").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(note)).andExpect(status().isCreated());
        var original = jdbc.queryForObject("SELECT id FROM expediente_historia WHERE titulo='Nota inicial'", Long.class);
        String correction = json.writeValueAsString(Map.of("title", "Nota corregida", "content", "Detalle corregido",
                "reason", "Aclaración del hallazgo"));
        String revisions = medical + "/history/" + original + "/corrections";
        mvc.perform(post(revisions).header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(correction)).andExpect(status().isCreated());
        mvc.perform(post(revisions).header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(correction)).andExpect(status().isConflict());
        mvc.perform(get(medical).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.history.length()").value(2))
                .andExpect(jsonPath("$.history[0].corrects").value(original.toString()))
                .andExpect(jsonPath("$.history[1].content").value("Observación de prueba"))
                .andExpect(jsonPath("$.history[1].superseded").value(true))
                .andExpect(jsonPath("$.timeline[?(@.type == 'VACCINE')]", org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath("$.timeline[?(@.type == 'CONSULTATION')]", org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath("$.timeline[?(@.type == 'WEIGHT')]", org.hamcrest.Matchers.hasSize(2)));
        mvc.perform(multipart(medical + "/attachments")
                .file(new org.springframework.mock.web.MockMultipartFile("file", "falso.pdf", "application/pdf", new byte[] {1}))
                .header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isUnsupportedMediaType());
        mvc.perform(multipart(medical + "/attachments")
                .file(new org.springframework.mock.web.MockMultipartFile("file", "informe.png", "image/png", png.toByteArray()))
                .header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isCreated());
        Long document = jdbc.queryForObject("SELECT id FROM expediente_adjunto WHERE nombre='informe.png'", Long.class);
        String download = medical + "/attachments/" + document;
        mvc.perform(get(download).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.startsWith("attachment")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().bytes(png.toByteArray()));
        mvc.perform(get(medical + "/attachments/99999").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNotFound());
        body.remove("initialWeight");
        body.put("ownerId", second);
        mvc.perform(put(detail).header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isOk())
                .andExpect(jsonPath("$.owner.id").value(second));
        mvc.perform(delete(detail).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isNoContent());
        mvc.perform(get(medical).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true));
        mvc.perform(post(medical + "/history").header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(note)).andExpect(status().isConflict());
        mvc.perform(get(detail).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.pet.active").value(false)).andExpect(jsonPath("$.pet.owner.id").value(second))
                .andExpect(jsonPath("$.clinical.consultations.length()").value(1));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM responsabilidad WHERE mascota_id = ? AND hasta IS NOT NULL",
                Long.class, Long.parseLong(pet))).isEqualTo(2L);
        jdbc.update("DELETE FROM usuario_rol WHERE usuario_id = ?", actor);
        jdbc.update("INSERT INTO usuario_rol (usuario_id, rol_id) SELECT ?, id FROM rol WHERE codigo = 'ASSISTANT'", actor);
        mvc.perform(get(download).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isForbidden());
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer).param("state", "ALL"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get(detail).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.clinical").doesNotExist());
        mvc.perform(get(path + "/owners").header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isForbidden());
        jdbc.update("UPDATE consulta SET cerrado_en=UTC_TIMESTAMP(6), evaluacion='Prueba', plan='Prueba' WHERE mascota_id=?",
                Long.parseLong(pet));
        mvc.perform(get(detail + "/photo").header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isNotFound());
    }

    @Test
    void closesAnAppointmentConsultationAndPreservesTheFinalizedSnapshot() throws Exception {
        long actor = jdbc.queryForObject("SELECT id FROM usuario WHERE login=?", Long.class, login);
        jdbc.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo IN ('RECEPTIONIST','VETERINARIAN')", actor);
        jdbc.update("INSERT INTO veterinario(usuario_id,activo) VALUES (?,TRUE)", actor);
        long vet = jdbc.queryForObject("SELECT id FROM veterinario WHERE usuario_id=?", Long.class, actor);
        String token = access(signIn());
        String bearer = "Bearer " + token;
        String owner = createResource("/api/v1/owners", Map.of("firstName","Ana","lastName","Consulta"), token);
        String species = jdbc.queryForObject("SELECT id FROM especie WHERE nombre='Perro'", String.class);
        String pet = createResource("/api/v1/pets", Map.of("name","Paciente consulta","speciesId",species,
                "sex","FEMALE","ownerId",owner,"birthPrecision","DESCONOCIDA"), token);
        jdbc.update("""
                INSERT INTO cita(mascota_id,propietario_id,veterinario_id,inicio,fin,motivo,estado)
                VALUES (?,?,?,UTC_TIMESTAMP(6) - INTERVAL 15 MINUTE,UTC_TIMESTAMP(6) + INTERVAL 15 MINUTE,
                'Control clínico','CHECKED_IN')
                """, pet,owner,vet);
        long appointment = jdbc.queryForObject("SELECT id FROM cita WHERE mascota_id=?", Long.class, pet);
        String base = "/api/v1/consultations";
        String open = json.writeValueAsString(Map.of("petId",pet,"vetId",vet,"appointmentId",appointment,"reason","Control clínico"));
        var created = mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(open)).andExpect(status().isCreated()).andExpect(jsonPath("$.editable").value(true)).andReturn();
        String id = json.readTree(created.getResponse().getContentAsString()).path("summary").path("id").asText();
        String detail = base + "/" + id;
        assertThat(jdbc.queryForObject("SELECT estado FROM cita WHERE id=?",String.class,appointment)).isEqualTo("IN_PROGRESS");
        mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(open)).andExpect(status().isConflict());
        mvc.perform(post(detail + "/close").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":0}")).andExpect(status().isUnprocessableEntity());
        jdbc.update("INSERT INTO signo_catalogo(codigo,nombre,unidad,minimo,maximo) VALUES ('TEST_O2','Saturación de prueba','%',0,100)");
        long diagnosis = jdbc.queryForObject("SELECT id FROM diagnostico_catalogo WHERE codigo='OTITIS'", Long.class);
        var payload = new java.util.HashMap<String,Object>();
        payload.put("version",0);
        payload.put("reason","Control clínico");
        payload.put("examination","Hallazgo original");
        payload.put("assessment","Evaluación de prueba");
        payload.put("treatment","Plan de seguimiento");
        payload.put("differential","Diagnóstico diferencial de prueba");
        payload.put("prognosis","Pronóstico registrado");
        payload.put("diagnoses",java.util.List.of(Map.of("catalogId",diagnosis,"certainty","SUSPECTED")));
        payload.put("vitals",Map.of("weight",5.25,"temperature",38.1,"heartRate",100,"respiratoryRate",22,
                "extra",Map.of("TEST_O2",101)));
        mvc.perform(put(detail).header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(payload))).andExpect(status().isUnprocessableEntity());
        payload.put("vitals",Map.of("weight",5.25,"temperature",38.1,"heartRate",100,"respiratoryRate",22,
                "extra",Map.of("TEST_O2",98)));
        String draft = json.writeValueAsString(payload);
        var saved = mvc.perform(put(detail).header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(draft)).andExpect(status().isOk()).andExpect(jsonPath("$.diagnoses[0].certainty").value("SUSPECTED"))
                .andExpect(jsonPath("$.vitals.extra.TEST_O2").value(98)).andReturn();
        long version = json.readTree(saved.getResponse().getContentAsString()).path("version").asLong();
        mvc.perform(put(detail).header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(draft)).andExpect(status().isConflict());
        String aideLogin = UUID.randomUUID().toString();
        String aidePassword = UUID.randomUUID().toString();
        accounts.saveAndFlush(new UserAccount(aideLogin,"Auxiliar de prueba",passwords.encode(aidePassword)));
        long aide = jdbc.queryForObject("SELECT id FROM usuario WHERE login=?", Long.class, aideLogin);
        jdbc.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='ASSISTANT'",aide);
        String aideBearer = "Bearer " + access(mvc.perform(csrfPost("/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("login",aideLogin,"password",aidePassword)))).andExpect(status().isOk()).andReturn());
        mvc.perform(get(detail).header(HttpHeaders.AUTHORIZATION,aideBearer)).andExpect(status().isNotFound());
        jdbc.update("INSERT INTO consulta_acceso(consulta_id,usuario_id) VALUES (?,?)",id,aide);
        mvc.perform(get(detail).header(HttpHeaders.AUTHORIZATION,aideBearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.measurementsOnly").value(true)).andExpect(jsonPath("$.treatment").doesNotExist());
        mvc.perform(put(detail).header(HttpHeaders.AUTHORIZATION,aideBearer).contentType(MediaType.APPLICATION_JSON)
                .content(draft)).andExpect(status().isForbidden());
        var measured = mvc.perform(put(detail + "/measurements").header(HttpHeaders.AUTHORIZATION,aideBearer)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                        Map.of("version",version,"vitals",Map.of("weight",5.5,"heartRate",102)))))
                .andExpect(status().isOk()).andReturn();
        long updated = json.readTree(measured.getResponse().getContentAsString()).path("version").asLong();
        mvc.perform(post(detail + "/close").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("version",updated)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.editable").value(false));
        assertThat(jdbc.queryForObject("SELECT estado FROM cita WHERE id=?",String.class,appointment)).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject("SELECT autor_id FROM mascota_peso WHERE mascota_id=?",Long.class,pet)).isEqualTo(aide);
        mvc.perform(get(detail).header(HttpHeaders.AUTHORIZATION,aideBearer)).andExpect(status().isNotFound());
        mvc.perform(put(detail).header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(draft)).andExpect(status().isConflict());
        mvc.perform(post(detail + "/amendments").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("reason","Precisión","content","Hallazgo aclarado"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.examination").value("Hallazgo original"))
                .andExpect(jsonPath("$.amendments[0].content").value("Hallazgo aclarado"));
        mvc.perform(get(base).header(HttpHeaders.AUTHORIZATION,bearer).param("pet",pet)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(get("/api/v1/medical-records/" + pet).header(HttpHeaders.AUTHORIZATION,bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timeline[?(@.type == 'CONSULTATION_AMENDMENT')]", org.hamcrest.Matchers.hasSize(1)));
    }

    @Test
    void recordsPreventiveCareAndResolvesRemindersWithTracedFollowUp() throws Exception {
        long actor=jdbc.queryForObject("SELECT id FROM usuario WHERE login=?",Long.class,login);
        jdbc.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo IN ('RECEPTIONIST','VETERINARIAN')",actor);
        jdbc.update("INSERT INTO veterinario(usuario_id,activo) VALUES (?,TRUE)",actor);
        long vet=jdbc.queryForObject("SELECT id FROM veterinario WHERE usuario_id=?",Long.class,actor);
        String token=access(signIn()), bearer="Bearer "+token, base="/api/v1/preventive";
        mvc.perform(get(base+"/catalog")).andExpect(status().isUnauthorized());
        mvc.perform(post(base+"/catalog/products").header(HttpHeaders.AUTHORIZATION,bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        String owner=createResource("/api/v1/owners",Map.of("firstName","Responsable","lastName","Prevención"),token);
        String species=jdbc.queryForObject("SELECT id FROM especie WHERE nombre='Perro'",String.class);
        String pet=createResource("/api/v1/pets",Map.of("name","Paciente preventivo","speciesId",species,"sex","UNKNOWN",
                "birthPrecision","DESCONOCIDA","ownerId",owner),token);
        var opened=mvc.perform(post("/api/v1/consultations").header(HttpHeaders.AUTHORIZATION,bearer)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                        Map.of("petId",pet,"vetId",vet,"reason","Control preventivo"))))
                .andExpect(status().isCreated()).andReturn();
        String visit=json.readTree(opened.getResponse().getContentAsString()).path("summary").path("id").asText();
        jdbc.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='ADMIN'",actor);
        try {
            mvc.perform(post(base+"/catalog/products").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("sku","TEST-PREV-V","name","Vacuna ficticia","kind","VACUNA",
                            "manufacturer","Fabricante de prueba","unit","unidad","lotControlled",true))))
                    .andExpect(status().isCreated());
            mvc.perform(post(base+"/catalog/products").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("sku","TEST-PREV-D","name","Antiparasitario ficticio","kind","DESPARASITACION",
                            "manufacturer","Fabricante de prueba","unit","unidad","lotControlled",false))))
                    .andExpect(status().isCreated());
            String product=jdbc.queryForObject("SELECT id FROM producto WHERE sku='TEST-PREV-V'",String.class);
            for (String code:java.util.List.of("PREV-VALID","PREV-EXPIRED")) {
                mvc.perform(post(base+"/catalog/lots").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("productId",product,"code",code,
                                "expiresAt",java.time.LocalDate.now().plusYears(code.equals("PREV-VALID")?1:-1).toString()))))
                        .andExpect(status().isCreated());
            }
        } finally {
            jdbc.update("DELETE FROM usuario_rol WHERE usuario_id=? AND rol_id=(SELECT id FROM rol WHERE codigo='ADMIN')",actor);
        }
        long product=jdbc.queryForObject("SELECT id FROM producto WHERE sku='TEST-PREV-V'",Long.class);
        long dewormer=jdbc.queryForObject("SELECT id FROM producto WHERE sku='TEST-PREV-D'",Long.class);
        long validLot=jdbc.queryForObject("SELECT id FROM lote WHERE codigo='PREV-VALID'",Long.class);
        long expiredLot=jdbc.queryForObject("SELECT id FROM lote WHERE codigo='PREV-EXPIRED'",Long.class);
        var today=java.time.LocalDate.now(java.time.ZoneId.of("America/Mexico_City"));
        var input=new java.util.HashMap<String,Object>(Map.of("consultationId",visit,"productId",product,
                "appliedAt",Instant.now().minusSeconds(172800).toString(),"dose",1,"unit","unidad","route","Vía de prueba",
                "nextDate",today.minusDays(1).toString(),"notes","Registro ficticio"));
        mvc.perform(post(base+"/applications").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(input))).andExpect(status().isUnprocessableEntity());
        input.put("lotId",expiredLot);
        mvc.perform(post(base+"/applications").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(input))).andExpect(status().isUnprocessableEntity());
        input.put("lotId",validLot);
        mvc.perform(post(base+"/applications").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(input))).andExpect(status().isCreated());
        long original=jdbc.queryForObject("SELECT id FROM aplicacion WHERE consulta_id=?",Long.class,visit);
        mvc.perform(get(base+"/reminders").header(HttpHeaders.AUTHORIZATION,bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == '"+original+"')].status").value(org.hamcrest.Matchers.contains("OVERDUE")));
        input.put("followsId",original);
        input.put("appliedAt",Instant.now().minusSeconds(1).toString());
        input.put("nextDate",today.plusDays(7).toString());
        input.put("productId",dewormer);
        input.remove("lotId");
        mvc.perform(post(base+"/applications").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(input))).andExpect(status().isUnprocessableEntity());
        input.put("productId",product);
        input.put("lotId",validLot);
        mvc.perform(post(base+"/applications").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(input))).andExpect(status().isCreated());
        mvc.perform(post(base+"/applications").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(input))).andExpect(status().isConflict());
        input.remove("followsId");
        input.remove("lotId");
        input.put("productId",dewormer);
        mvc.perform(post(base+"/applications").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(input))).andExpect(status().isCreated());
        mvc.perform(get(base+"/pets/"+pet).header(HttpHeaders.AUTHORIZATION,bearer)).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL,"no-store"))
                .andExpect(jsonPath("$.vaccines.length()").value(2))
                .andExpect(jsonPath("$.dewormings.length()").value(1))
                .andExpect(jsonPath("$.vaccines[0].application.manufacturer").value("Fabricante de prueba"));
        mvc.perform(get(base+"/calendar").header(HttpHeaders.AUTHORIZATION,bearer).param("from",today.toString())
                .param("until",today.plusDays(30).toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2));
        mvc.perform(get(base+"/reminders").header(HttpHeaders.AUTHORIZATION,bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == '"+original+"')]",org.hamcrest.Matchers.hasSize(0)));
        jdbc.update("UPDATE consulta SET evaluacion='Evaluación',plan='Plan',cerrado_en=UTC_TIMESTAMP(6) WHERE id=?",visit);
        mvc.perform(post(base+"/applications").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(input))).andExpect(status().isForbidden());
        mvc.perform(delete(base+"/applications/"+original).header(HttpHeaders.AUTHORIZATION,bearer)).andExpect(status().isForbidden());
        String otherLogin=UUID.randomUUID().toString();
        accounts.saveAndFlush(new UserAccount(otherLogin,"Otro profesional",passwords.encode(UUID.randomUUID().toString())));
        long other=jdbc.queryForObject("SELECT id FROM usuario WHERE login=?",Long.class,otherLogin);
        jdbc.update("INSERT INTO veterinario(usuario_id,activo) VALUES (?,TRUE)",other);
        jdbc.update("UPDATE consulta SET veterinario_id=(SELECT id FROM veterinario WHERE usuario_id=?) WHERE id=?",other,visit);
        mvc.perform(get(base+"/pets/"+pet).header(HttpHeaders.AUTHORIZATION,bearer)).andExpect(status().isNotFound());
    }

    @Test
    void issuesImmutablePrescriptionPdfsAndSerializesAuditedCorrections() throws Exception {
        long actor=jdbc.queryForObject("SELECT id FROM usuario WHERE login=?",Long.class,login);
        jdbc.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo IN ('RECEPTIONIST','VETERINARIAN')",actor);
        jdbc.update("INSERT INTO veterinario(usuario_id,activo) VALUES (?,TRUE)",actor);
        long vet=jdbc.queryForObject("SELECT id FROM veterinario WHERE usuario_id=?",Long.class,actor);
        String token=access(signIn()),bearer="Bearer "+token,base="/api/v1/prescriptions";
        mvc.perform(get(base)).andExpect(status().isUnauthorized());
        String owner=createResource("/api/v1/owners",Map.of("firstName","Responsable","lastName","Receta"),token);
        String species=jdbc.queryForObject("SELECT id FROM especie WHERE nombre='Perro'",String.class);
        String pet=createResource("/api/v1/pets",Map.of("name","Paciente receta","speciesId",species,"sex","UNKNOWN",
                "birthPrecision","DESCONOCIDA","ownerId",owner),token);
        var visitResponse=mvc.perform(post("/api/v1/consultations").header(HttpHeaders.AUTHORIZATION,bearer)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                        Map.of("petId",pet,"vetId",vet,"reason","Atención de prueba"))))
                .andExpect(status().isCreated()).andReturn();
        String visit=json.readTree(visitResponse.getResponse().getContentAsString()).path("summary").path("id").asText();
        var schedule=Map.of("frequency","Frecuencia indicada","duration","Duración indicada");
        var item=new java.util.HashMap<String,Object>(Map.of("medicine","Medicamento ficticio","dose",1,"unit","unidad",
                "route","Vía de prueba","schedule",schedule,"instructions","Indicación de prueba"));
        var content=Map.of("treatment",Map.of("instructions","Plan introducido por el veterinario"),"items",java.util.List.of(item));
        String issue=json.writeValueAsString(Map.of("consultationId",visit,"content",content));
        mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(issue)).andExpect(status().isUnprocessableEntity());
        mvc.perform(put(base+"/profile").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"registration\":\"TEST-PROF-18\"}")).andExpect(status().isOk());
        mvc.perform(put(base+"/settings").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isForbidden());
        jdbc.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='ADMIN'",actor);
        try {
            var settings=Map.of("clinic",Map.of("name","Clínica de prueba","address","Dirección ficticia","contact","Contacto ficticio"),"version",-1);
            mvc.perform(put(base+"/settings").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(settings))).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
            mvc.perform(put(base+"/settings").header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(settings))).andExpect(status().isConflict());
        } finally {
            jdbc.update("DELETE FROM usuario_rol WHERE usuario_id=? AND rol_id=(SELECT id FROM rol WHERE codigo='ADMIN')",actor);
        }
        item.put("dose",0);
        mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("consultationId",visit,"content",content))))
                .andExpect(status().isUnprocessableEntity());
        item.put("dose",1);
        var response=mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("consultationId",visit,"content",content))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.version").value(1)).andReturn();
        String id=json.readTree(response.getResponse().getContentAsString()).path("id").asText();
        String detail=base+"/"+id;
        var first=mvc.perform(get(detail+"/pdf").param("version","1").header(HttpHeaders.AUTHORIZATION,bearer))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CONTENT_TYPE,"application/pdf"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL,"no-store")).andReturn().getResponse().getContentAsByteArray();
        try (var document=org.apache.pdfbox.Loader.loadPDF(first)) {
            assertThat(new org.apache.pdfbox.text.PDFTextStripper().getText(document))
                    .contains("Clínica de prueba","TEST-PROF-18","Paciente receta","Medicamento ficticio");
        }
        jdbc.update("UPDATE clinica_receta SET nombre='Clínica modificada' WHERE id=1");
        jdbc.update("UPDATE mascota SET nombre='Nombre actualizado' WHERE id=?",pet);
        mvc.perform(get(detail).param("version","1").header(HttpHeaders.AUTHORIZATION,bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshot.patient").value("Paciente receta"))
                .andExpect(jsonPath("$.snapshot.clinic.name").value("Clínica de prueba"));
        item.put("dose","2.123456");
        String correction=json.writeValueAsString(Map.of("expectedVersion",1,"reason","Corrección de prueba","content",content));
        var barrier=new java.util.concurrent.CyclicBarrier(2);
        try (var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> change=()->{
                barrier.await(10,java.util.concurrent.TimeUnit.SECONDS);
                return mvc.perform(post(detail+"/corrections").header(HttpHeaders.AUTHORIZATION,bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(correction)).andReturn().getResponse().getStatus();
            };
            var left=executor.submit(change);
            var right=executor.submit(change);
            assertThat(java.util.List.of(left.get(30,java.util.concurrent.TimeUnit.SECONDS),right.get(30,java.util.concurrent.TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201,409);
        }
        mvc.perform(get(detail).header(HttpHeaders.AUTHORIZATION,bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2)).andExpect(jsonPath("$.items[0].dose").value("2.123456"));
        mvc.perform(get(detail).param("version","1").header(HttpHeaders.AUTHORIZATION,bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].dose").value("1.000000"));
        var original=mvc.perform(get(detail+"/pdf").param("version","1").header(HttpHeaders.AUTHORIZATION,bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(original).isEqualTo(first);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM receta_version WHERE receta_id=?",Long.class,id)).isEqualTo(2);
        String strangerLogin=UUID.randomUUID().toString(),strangerPassword=UUID.randomUUID().toString();
        accounts.saveAndFlush(new UserAccount(strangerLogin,"Profesional ajeno",passwords.encode(strangerPassword)));
        long stranger=jdbc.queryForObject("SELECT id FROM usuario WHERE login=?",Long.class,strangerLogin);
        jdbc.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='VETERINARIAN'",stranger);
        jdbc.update("INSERT INTO veterinario(usuario_id,activo,registro_profesional) VALUES (?,TRUE,'OTRO-18')",stranger);
        String other="Bearer "+access(mvc.perform(csrfPost("/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("login",strangerLogin,"password",strangerPassword))))
                .andExpect(status().isOk()).andReturn());
        mvc.perform(get(detail).header(HttpHeaders.AUTHORIZATION,other)).andExpect(status().isNotFound());
        mvc.perform(get(detail+"/pdf").header(HttpHeaders.AUTHORIZATION,other)).andExpect(status().isNotFound());
        mvc.perform(post(detail+"/corrections").header(HttpHeaders.AUTHORIZATION,other).contentType(MediaType.APPLICATION_JSON)
                .content(correction)).andExpect(status().isNotFound());
        mvc.perform(put(detail).header(HttpHeaders.AUTHORIZATION,bearer).contentType(MediaType.APPLICATION_JSON)
                .content(correction)).andExpect(status().isForbidden());
    }

    private String cookieValue(MvcResult response, String name) {
        String prefix = name + "=";
        return response.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(cookie -> cookie.startsWith(prefix)).findFirst().orElseThrow()
                .split(";", 2)[0].substring(prefix.length());
    }
}
