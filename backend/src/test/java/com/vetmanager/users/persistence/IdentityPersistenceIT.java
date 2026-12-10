package com.vetmanager.users.persistence;

import java.util.UUID;
import java.util.Base64;
import java.security.SecureRandom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@ActiveProfiles("mysql")
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
class IdentityPersistenceIT {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("vetmanager_it")
            .withUsername("vetmanager_it")
            .withPassword(UUID.randomUUID().toString());

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        com.vetmanager.testing.IsolatedDatabase.configure(registry,MYSQL);
        byte[] jwtKey = new byte[32];
        new SecureRandom().nextBytes(jwtKey);
        registry.add("VET_JWT_KEY", () -> Base64.getEncoder().encodeToString(jwtKey));
        registry.add("VET_DB_URL", MYSQL::getJdbcUrl);
        registry.add("VET_DB_USER", MYSQL::getUsername);
        registry.add("VET_DB_PASSWORD", MYSQL::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserAccountRepository accounts;

    @Autowired
    private RoleRepository roles;

    @Autowired
    private PermissionRepository permissions;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private TransactionTemplate transactions;

    @Test
    void connectsAndAppliesV1() {
        assertThat(jdbc.queryForObject("SELECT VERSION()", String.class)).startsWith("8.4.");
        assertThat(jdbc.queryForObject("SELECT @@session.time_zone", String.class)).isEqualTo("+00:00");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history WHERE version = '1' AND success = 1
                """, Integer.class)).isEqualTo(1);
    }

    @Test
    void reloadsCommittedIdentityWithRolesAndPermissions() {
        String password = UUID.randomUUID().toString();
        String login = "test-" + UUID.randomUUID();
        String hash = encoder.encode(password);

        transactions.executeWithoutResult(status -> {
            Permission permission = permissions.save(new Permission("AGENDA_LECTURA"));
            Role role = new Role("RECEPCION");
            role.addPermission(permission);
            roles.save(role);
            UserAccount account = new UserAccount(login, "Cuenta de prueba", hash);
            account.addRole(role);
            accounts.save(account);
        });

        transactions.executeWithoutResult(status -> {
            UserAccount account = accounts.findByLogin(login).orElseThrow();
            assertThat(account.getRoles()).singleElement().satisfies(role -> {
                assertThat(role.getCode()).isEqualTo("RECEPCION");
                assertThat(role.getPermissions()).extracting(Permission::getCode).containsExactly("AGENDA_LECTURA");
            });
            assertThat(account.matchesPassword(password, encoder)).isTrue();
        });

        assertThat(jdbc.queryForObject("SELECT password_hash FROM usuario WHERE login = ?", String.class, login))
                .isEqualTo(hash).isNotEqualTo(password);
        assertThatThrownBy(() -> accounts.saveAndFlush(new UserAccount(login, "Duplicado", hash)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsOrphanRoleAssignment() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO usuario_rol (usuario_id, rol_id) VALUES (?, ?)",
                Long.MAX_VALUE, Long.MAX_VALUE)).isInstanceOf(DataIntegrityViolationException.class);
    }
}
