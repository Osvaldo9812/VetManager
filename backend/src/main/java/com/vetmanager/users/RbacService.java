package com.vetmanager.users;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.MDC;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("mysql")
public class RbacService {

    private static final String ADMIN = "ADMIN";
    private static final Set<String> INITIAL_ROLES = Set.of(ADMIN, "VETERINARIAN", "RECEPTIONIST", "ASSISTANT",
            "PHARMACIST", "CASHIER");
    private static final Set<String> SYSTEM_PERMISSIONS = Set.of("USERS_READ", "USERS_WRITE", "USERS_ASSIGN",
            "ROLES_READ", "ROLES_WRITE", "ROLES_ASSIGN", "PERMISSIONS_READ", "PERMISSIONS_WRITE", "AUDIT_READ",
            "OWNERS_READ", "OWNERS_WRITE", "OWNERS_ARCHIVE",
            "PETS_READ", "PETS_READ_ASSIGNED", "PETS_WRITE", "PETS_ARCHIVE", "PETS_CLINICAL", "PETS_MEASURE",
            "AGENDA_READ", "AGENDA_WRITE", "AGENDA_CONFIG", "MEDICAL_READ", "MEDICAL_WRITE",
            "CONSULTATION_WRITE", "CONSULTATION_MEASURE", "CONSULTATION_CONFIG",
            "PREVENTIVE_READ", "PREVENTIVE_WRITE", "PREVENTIVE_CONFIG",
            "PRESCRIPTION_READ", "PRESCRIPTION_WRITE", "PRESCRIPTION_CONFIG",
            "HOSPITALIZATION_READ","HOSPITALIZATION_WRITE","HOSPITALIZATION_CARE","HOSPITALIZATION_CONFIG",
            "SURGERY_READ","SURGERY_WRITE","SURGERY_CARE",
            "LAB_READ","LAB_REQUEST","LAB_PROCESS","LAB_REVIEW","LAB_CONFIG",
            "INVENTORY_READ","INVENTORY_CATALOG","INVENTORY_MOVE","INVENTORY_ADJUST","INVENTORY_EXPORT","PURCHASE_READ","PURCHASE_WRITE","PURCHASE_RECEIVE","PURCHASE_RETURN","SUPPLIERS_WRITE","SALE_READ","SALE_WRITE","SALE_PAY","SALE_DISCOUNT","SALE_DISPENSE","SALE_REFUND","SALE_CONFIG","CASH_READ","CASH_OPERATE","CASH_MOVE","CASH_ADMIN","BILLING_READ","BILLING_WRITE","BILLING_STAMP","BILLING_CANCEL","BILLING_CONFIG","REPORT_PATIENTS","REPORT_CLINICAL","REPORT_APPOINTMENTS","REPORT_INVENTORY","REPORT_MEDICINES","REPORT_FINANCE","REPORT_STAFF","REPORT_EXPORT","EXPENSE_WRITE","BRANCH_MANAGE","BRANCH_ALL","NOTIFICATIONS_READ","NOTIFICATIONS_MANAGE","NOTIFICATIONS_CONFIG","NOTIFICATIONS_FOLLOW_UP");
    private static final String USER = "SELECT id, login, nombre, desactivado_en FROM usuario";
    private static final int PAGE_SIZE = 30;
    private final JdbcClient db;
    private final PasswordEncoder encoder;
    private final ObjectMapper json;

    RbacService(JdbcClient db, PasswordEncoder encoder, ObjectMapper json) {
        this.db = db;
        this.encoder = encoder;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public Page users(int page) {
        var users = db.sql(USER + " ORDER BY id LIMIT ? OFFSET ?").param(PAGE_SIZE + 1)
                .param((long) page * PAGE_SIZE).query((rs, row) -> new User(
                        rs.getString("id"), rs.getString("login"), rs.getString("nombre"),
                        rs.getObject("desactivado_en") == null, List.of())).list();
        return new Page(users.stream().limit(PAGE_SIZE).map(this::withRoles).toList(), users.size() > PAGE_SIZE);
    }

    @Transactional(readOnly = true)
    public User user(long id) {
        return withRoles(db.sql(USER + " WHERE id = ?").param(id)
                .query((rs, row) -> new User(rs.getString("id"), rs.getString("login"), rs.getString("nombre"),
                        rs.getObject("desactivado_en") == null, List.of())).optional()
                .orElseThrow(RbacService::missing));
    }

    @Transactional(readOnly = true)
    public List<Role> roles() {
        return catalog("rol").stream().map(code -> role(Long.parseLong(code.id()))).toList();
    }

    @Transactional(readOnly = true)
    public Role role(long id) {
        Code code = code("rol", id);
        return new Role(code.id(), code.code(), INITIAL_ROLES.contains(code.code()), ADMIN.equals(code.code()),
                db.sql("SELECT permiso_id FROM rol_permiso WHERE rol_id = ? ORDER BY permiso_id")
                        .param(id).query(String.class).list());
    }

    public List<Code> permissions() {
        return catalog("permiso");
    }

    public Code permission(long id) {
        return code("permiso", id);
    }

    @Transactional
    public User createUser(long actor, String login, String name, String password) {
        lockAndAuthorize(actor, "USERS_WRITE");
        long id = insertUser(login, name, password);
        audit(actor, "CREAR", "usuario", id, Map.of("activo", true));
        return user(id);
    }

    @Transactional
    public User editUser(long actor, long id, String login, String name, String password) {
        Actor scope = lockAndAuthorize(actor, "USERS_WRITE");
        User before = user(id);
        checkTarget(scope, id);
        db.sql("UPDATE usuario SET login = ?, nombre = ?, actualizado_por = ? WHERE id = ?")
                .params(login.strip(), name.strip(), actor, id).update();
        boolean changedPassword = password != null;
        if (changedPassword) {
            db.sql("UPDATE usuario SET password_hash = ? WHERE id = ?").params(hash(password), id).update();
            revoke(id);
        }
        audit(actor, "EDITAR", "usuario", id, Map.of("loginAnterior", before.login(), "loginNuevo", login.strip(),
                "nombreModificado", !before.name().equals(name.strip()), "passwordModificado", changedPassword));
        return user(id);
    }

    @Transactional
    public User setActive(long actor, long id, boolean active) {
        Actor scope = lockAndAuthorize(actor, "USERS_WRITE");
        User before = user(id);
        checkTarget(scope, id);
        if (before.active() == active) {
            return before;
        }
        if (!active) {
            keepAdministrator(id);
        }
        String timestamp = active ? "NULL" : "CURRENT_TIMESTAMP(6)";
        db.sql("UPDATE usuario SET desactivado_en = " + timestamp + ", actualizado_por = ? WHERE id = ?")
                .params(actor, id).update();
        if (!active) {
            revoke(id);
        }
        audit(actor, active ? "ACTIVAR" : "DESACTIVAR", "usuario", id,
                Map.of("antes", before.active(), "despues", active));
        return user(id);
    }

    @Transactional
    public User assignRoles(long actor, long id, Set<Long> roleIds) {
        Actor scope = lockAndAuthorize(actor, "USERS_ASSIGN");
        User before = user(id);
        checkTarget(scope, id);
        Set<String> next = new HashSet<>();
        for (long roleId : roleIds) {
            var code = code("rol", roleId);
            checkScope(scope, ADMIN.equals(code.code()), rolePermissions(roleId));
            next.add(code.id());
        }
        if (!next.contains(adminId().toString())) {
            keepAdministrator(id);
        }
        replaceLinks("usuario_rol", "usuario_id", "rol_id", id, roleIds, actor);
        audit(actor, "ASIGNAR_ROLES", "usuario", id,
                Map.of("antes", before.roleIds(), "despues", next.stream().sorted().toList()));
        return user(id);
    }

    @Transactional
    public Code saveCatalog(long actor, boolean role, Long id, String value) {
        String table = role ? "rol" : "permiso";
        Actor scope = lockAndAuthorize(actor, role ? "ROLES_WRITE" : "PERMISSIONS_WRITE");
        if (id == null) {
            protectCode(value, role);
            long created = insert("INSERT INTO " + table + " (codigo, creado_por) VALUES (?, ?)", value, actor);
            audit(actor, "CREAR", table, created, Map.of("codigo", value));
            return code(table, created);
        }
        Code before = code(table, id);
        protectCode(before.code(), role);
        protectCode(value, role);
        checkCatalogScope(scope, role, id);
        db.sql("UPDATE " + table + " SET codigo = ? WHERE id = ?").params(value, id).update();
        audit(actor, "EDITAR", table, id, Map.of("antes", before.code(), "despues", value));
        return code(table, id);
    }

    @Transactional
    public void deleteCatalog(long actor, boolean role, long id) {
        String table = role ? "rol" : "permiso";
        Actor scope = lockAndAuthorize(actor, role ? "ROLES_WRITE" : "PERMISSIONS_WRITE");
        Code before = code(table, id);
        protectCode(before.code(), role);
        checkCatalogScope(scope, role, id);
        if (role && count("SELECT COUNT(*) FROM rol_permiso WHERE rol_id = ?", id) != 0) {
            throw conflict("Quita los permisos del rol antes de eliminarlo.");
        }
        db.sql("DELETE FROM " + table + " WHERE id = ?").param(id).update();
        audit(actor, "ELIMINAR", table, id, Map.of("codigo", before.code()));
    }

    @Transactional
    public Role assignPermissions(long actor, long id, Set<Long> permissionIds) {
        Actor scope = lockAndAuthorize(actor, "ROLES_ASSIGN");
        Role before = role(id);
        if (before.fixedPermissions()) {
            throw conflict("Los permisos de ADMIN están reservados.");
        }
        Set<String> nextCodes = new HashSet<>();
        for (long permissionId : permissionIds) {
            nextCodes.add(code("permiso", permissionId).code());
        }
        nextCodes.addAll(rolePermissions(id));
        checkScope(scope, false, nextCodes);
        replaceLinks("rol_permiso", "rol_id", "permiso_id", id, permissionIds, actor);
        audit(actor, "ASIGNAR_PERMISOS", "rol", id, Map.of("antes", before.permissionIds(),
                "despues", permissionIds.stream().sorted().map(String::valueOf).toList()));
        return role(id);
    }

    public List<Audit> auditLog() {
        return db.sql("""
                SELECT id, creado_en, actor_id, accion, entidad_tipo, entidad_id, trace_id, metadatos
                FROM auditoria_evento ORDER BY id DESC LIMIT 100
                """).query((rs, row) -> new Audit(rs.getString("id"), rs.getString("creado_en"),
                        rs.getString("actor_id"), rs.getString("accion"), rs.getString("entidad_tipo"),
                        rs.getString("entidad_id"), rs.getString("trace_id"),
                        rs.getString("metadatos"))).list();
    }

    @Transactional
    public void bootstrap(String login, String password, boolean create) {
        Long admin = adminId();
        if (activeAdministrators() != 0) {
            throw conflict("Ya existe una cuenta ADMIN activa.");
        }
        long id = create ? insertUser(login, "Cuenta inicial", password)
                : db.sql("SELECT id FROM usuario WHERE login = ? AND desactivado_en IS NULL")
                        .param(login.strip()).query(Long.class).optional().orElseThrow(RbacService::missing);
        db.sql("""
                INSERT INTO usuario_rol (usuario_id, rol_id) VALUES (?, ?)
                ON DUPLICATE KEY UPDATE rol_id = usuario_rol.rol_id
                """).params(id, admin).update();
        audit(null, "APROVISIONAR_ADMIN", "usuario", id, Map.of("cuentaNueva", create));
    }

    private long insertUser(String login, String name, String password) {
        return insert("INSERT INTO usuario (login, nombre, password_hash) VALUES (?, ?, ?)",
                login.strip(), name.strip(), hash(password));
    }

    private User withRoles(User user) {
        return new User(user.id(), user.login(), user.name(), user.active(),
                db.sql("SELECT rol_id FROM usuario_rol WHERE usuario_id = ? ORDER BY rol_id")
                        .param(Long.parseLong(user.id())).query(String.class).list());
    }

    private List<Code> catalog(String table) {
        return db.sql("SELECT id, codigo FROM " + table + " ORDER BY codigo")
                .query((rs, row) -> entry(table, rs.getString("id"), rs.getString("codigo"))).list();
    }

    private Code code(String table, long id) {
        return db.sql("SELECT id, codigo FROM " + table + " WHERE id = ?").param(id)
                .query((rs, row) -> entry(table, rs.getString("id"), rs.getString("codigo")))
                .optional().orElseThrow(RbacService::missing);
    }

    private static Code entry(String table, String id, String code) {
        return new Code(id, code, ("rol".equals(table) ? INITIAL_ROLES : SYSTEM_PERMISSIONS).contains(code));
    }

    private void checkCatalogScope(Actor actor, boolean role, long id) {
        if (role) {
            checkScope(actor, false, rolePermissions(id));
        } else if (!actor.admin() && count("SELECT COUNT(*) FROM rol_permiso WHERE permiso_id = ?", id) != 0) {
            throw forbidden();
        }
    }

    private Actor lockAndAuthorize(long actor, String required) {
        adminId();
        if (count("SELECT COUNT(*) FROM usuario WHERE id = ? AND desactivado_en IS NULL", actor) == 0) {
            throw forbidden();
        }
        Set<String> permissions = userPermissions(actor);
        if (!permissions.contains(required)) {
            throw forbidden();
        }
        return new Actor(isAdmin(actor), permissions);
    }

    private Long adminId() {
        return db.sql("SELECT id FROM rol WHERE codigo = 'ADMIN' FOR UPDATE").query(Long.class).single();
    }

    private boolean isAdmin(long id) {
        return count("""
                SELECT COUNT(*) FROM usuario_rol ur JOIN rol r ON r.id = ur.rol_id
                WHERE ur.usuario_id = ? AND r.codigo = 'ADMIN'
                """, id) > 0;
    }

    private int activeAdministrators() {
        return count("""
                SELECT COUNT(*) FROM usuario u JOIN usuario_rol ur ON ur.usuario_id = u.id
                JOIN rol r ON r.id = ur.rol_id WHERE u.desactivado_en IS NULL AND r.codigo = 'ADMIN'
                """);
    }

    private void keepAdministrator(long id) {
        if (isAdmin(id) && user(id).active() && activeAdministrators() <= 1) {
            throw conflict("Debe permanecer al menos una cuenta ADMIN activa.");
        }
    }

    private Set<String> userPermissions(long id) {
        return Set.copyOf(db.sql("""
                SELECT DISTINCT p.codigo FROM usuario_rol ur JOIN rol_permiso rp ON rp.rol_id = ur.rol_id
                JOIN permiso p ON p.id = rp.permiso_id WHERE ur.usuario_id = ?
                """).param(id).query(String.class).list());
    }

    private Set<String> rolePermissions(long id) {
        return Set.copyOf(db.sql("""
                SELECT p.codigo FROM rol_permiso rp JOIN permiso p ON p.id = rp.permiso_id WHERE rp.rol_id = ?
                """).param(id).query(String.class).list());
    }

    private void checkTarget(Actor actor, long userId) {
        checkScope(actor, isAdmin(userId), userPermissions(userId));
    }

    private void checkScope(Actor actor, boolean adminTarget, Set<String> permissions) {
        if (!actor.admin() && (adminTarget || !actor.permissions().containsAll(permissions))) {
            throw forbidden();
        }
    }

    private void replaceLinks(String table, String owner, String target, long id, Set<Long> next, long actor) {
        var existing = new HashSet<>(db.sql("SELECT " + target + " FROM " + table + " WHERE " + owner + " = ?")
                .param(id).query(Long.class).list());
        for (long current : existing) {
            if (!next.contains(current)) {
                db.sql("DELETE FROM " + table + " WHERE " + owner + " = ? AND " + target + " = ?")
                        .params(id, current).update();
            }
        }
        for (long link : next) {
            if (!existing.contains(link)) {
                db.sql("INSERT INTO " + table + " (" + owner + ", " + target + ", creado_por) VALUES (?, ?, ?)")
                        .params(id, link, actor).update();
            }
        }
    }

    private void revoke(long id) {
        db.sql("UPDATE sesion SET revocada_en = CURRENT_TIMESTAMP(6) WHERE usuario_id = ? AND revocada_en IS NULL")
                .param(id).update();
    }

    private String hash(String password) {
        if (password == null || password.length() < 12 || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new RbacError(HttpStatus.UNPROCESSABLE_ENTITY, "PASSWORD_INVALIDO",
                    "Usa al menos 12 caracteres y un máximo de 72 bytes para la contraseña.");
        }
        return encoder.encode(password);
    }

    private void audit(Long actor, String action, String entity, long id, Map<String, ?> changes) {
        try {
            db.sql("""
                    INSERT INTO auditoria_evento (actor_id, accion, entidad_tipo, entidad_id, trace_id, metadatos)
                    VALUES (:actor, :action, :entity, :id, :trace, :changes)
                    """).param("actor", actor, java.sql.Types.BIGINT).param("action", action)
                    .param("entity", entity).param("id", id).param("trace", MDC.get("traceId"), java.sql.Types.VARCHAR)
                    .param("changes", json.writeValueAsString(changes)).update();
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Error al registrar auditoría", exception);
        }
    }

    private long insert(String sql, Object... values) {
        var keys = new GeneratedKeyHolder();
        db.sql(sql).params(values).update(keys);
        return keys.getKeyAs(Number.class).longValue();
    }

    private int count(String sql, Object... values) {
        return db.sql(sql).params(values).query(Integer.class).single();
    }

    private void protectCode(String code, boolean role) {
        if ((role ? INITIAL_ROLES : SYSTEM_PERMISSIONS).contains(code)) {
            throw conflict("El código del sistema está reservado.");
        }
    }

    private static RbacError conflict(String detail) {
        return new RbacError(HttpStatus.CONFLICT, "CONFLICTO_RBAC", detail);
    }

    private static RbacError forbidden() {
        return new RbacError(HttpStatus.FORBIDDEN, "ACCESO_DENEGADO", "La operación excede tus permisos.");
    }

    private static RbacError missing() {
        return new RbacError(HttpStatus.NOT_FOUND, "REGISTRO_NO_ENCONTRADO", "El registro solicitado no existe.");
    }

    private record Actor(boolean admin, Set<String> permissions) {}
    record User(String id, String login, String name, boolean active, List<String> roleIds) {}
    record Page(List<User> items, boolean hasNext) {}
    record Code(String id, String code, boolean reserved) {}
    record Role(String id, String code, boolean reserved, boolean fixedPermissions, List<String> permissionIds) {}
    record Audit(String id, String time, String actorId, String action, String entity, String entityId,
                 String traceId, String changes) {}
}
