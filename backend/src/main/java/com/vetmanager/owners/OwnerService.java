package com.vetmanager.owners;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

import com.vetmanager.owners.OwnerDtos.Detail;
import com.vetmanager.owners.OwnerDtos.Input;
import com.vetmanager.owners.OwnerDtos.OwnerPage;
import com.vetmanager.owners.OwnerDtos.PetLink;
import com.vetmanager.owners.OwnerDtos.State;
import com.vetmanager.owners.OwnerDtos.Summary;
import org.slf4j.MDC;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("mysql")
class OwnerService {

    private final OwnerRepository owners;
    private final JdbcClient db;

    OwnerService(OwnerRepository owners, JdbcClient db) {
        this.owners = owners;
        this.db = db;
    }

    @Transactional(readOnly = true)
    OwnerPage list(String query, State state, LocalDate from, LocalDate to, int page, int size) {
        checkDate(from, "registeredFrom");
        checkDate(to, "registeredTo");
        if (from != null && to != null && from.isAfter(to)) {
            throw OwnerError.invalid("registeredTo", "La fecha final debe ser igual o posterior a la inicial.");
        }
        String search = OwnerContact.name(query);
        Boolean archived = state == State.ALL ? null : state == State.ARCHIVED;
        var result = owners.search(OwnerContact.textSearch(search), OwnerContact.phoneSearch(search), archived,
                from == null ? null : from.atStartOfDay(), to == null ? null : to.plusDays(1).atStartOfDay(),
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("registeredAt"), Sort.Order.desc("id"))));
        return new OwnerPage(result.map(this::summary).getContent(), result.getTotalElements(), page, size);
    }

    @Transactional(readOnly = true)
    Detail get(long id) {
        return detail(owners.findById(id).orElseThrow(OwnerService::missing));
    }

    @Transactional
    Summary create(long actor, Input input) {
        lockDuplicates();
        Owner owner = new Owner();
        owner.registeredAt = now();
        owner.createdBy = actor;
        apply(owner, input, actor);
        owners.saveAndFlush(owner);
        audit(actor, owner.id, "CREAR_PROPIETARIO");
        return summary(owner);
    }

    @Transactional
    Summary edit(long actor, long id, Input input) {
        lockDuplicates();
        Owner owner = owners.lockById(id).orElseThrow(OwnerService::missing);
        if (owner.archivedAt != null) {
            throw OwnerError.conflict("PROPIETARIO_ARCHIVADO", "El propietario archivado es de solo lectura.");
        }
        apply(owner, input, actor);
        audit(actor, id, "EDITAR_PROPIETARIO");
        return summary(owner);
    }

    @Transactional
    void archive(long actor, long id) {
        Owner owner = owners.lockById(id).orElseThrow(OwnerService::missing);
        if (owner.archivedAt != null) return;
        if (db.sql("SELECT EXISTS(SELECT 1 FROM responsabilidad WHERE propietario_id = ? AND hasta IS NULL)")
                .param(id).query(Boolean.class).single()) {
            throw OwnerError.conflict("RESPONSABILIDADES_VIGENTES",
                    "El propietario tiene mascotas vinculadas actualmente. Resuelve esos vínculos antes de archivarlo.");
        }
        owner.archivedAt = now();
        owner.updatedBy = actor;
        audit(actor, id, "ARCHIVAR_PROPIETARIO");
    }

    private void apply(Owner owner, Input input, long actor) {
        String firstName = OwnerContact.name(input.firstName());
        String lastName = OwnerContact.name(input.lastName());
        String phone = OwnerContact.phone(input.phone(), "phone");
        String email = OwnerContact.email(input.email());
        String emergencyName = OwnerContact.name(input.emergencyName());
        String emergencyPhone = OwnerContact.phone(input.emergencyPhone(), "emergencyPhone");
        if ((emergencyName == null) != (emergencyPhone == null)) {
            throw OwnerError.invalid(emergencyName == null ? "emergencyName" : "emergencyPhone",
                    "Captura nombre y teléfono del contacto de emergencia juntos.");
        }
        boolean identityChanged = !Objects.equals(owner.firstName, firstName)
                || !Objects.equals(owner.lastName, lastName)
                || !Objects.equals(owner.phone, phone) || !Objects.equals(owner.email, email);
        if (identityChanged && !input.confirmDuplicate()
                && owners.countMatches(owner.id, firstName, lastName, phone, email) > 0) {
            throw OwnerError.conflict("POSIBLE_DUPLICADO",
                    "Existe una coincidencia de nombre, teléfono o correo. Confirma si son personas distintas.");
        }
        owner.firstName = firstName;
        owner.lastName = lastName;
        owner.phone = phone;
        owner.email = email;
        owner.address = OwnerContact.optional(input.address());
        owner.emergencyName = emergencyName;
        owner.emergencyPhone = emergencyPhone;
        owner.updatedBy = actor;
    }

    private void lockDuplicates() {
        db.sql("SELECT id FROM propietario_guardia WHERE id = 1 FOR UPDATE").query(Integer.class).single();
    }

    private void audit(long actor, long id, String action) {
        db.sql("""
                INSERT INTO auditoria_evento (actor_id, accion, entidad_tipo, entidad_id, trace_id, metadatos)
                VALUES (:actor, :action, 'propietario', :id, :trace, JSON_OBJECT())
                """).param("actor", actor).param("action", action).param("id", id)
                .param("trace", MDC.get("traceId"), java.sql.Types.VARCHAR).update();
    }

    private Detail detail(Owner owner) {
        List<PetLink> pets = db.sql("""
                SELECT r.id, r.mascota_id, r.desde, r.hasta, m.codigo, m.nombre, e.nombre AS especie
                FROM responsabilidad r JOIN mascota m ON m.id = r.mascota_id
                JOIN especie e ON e.id = m.especie_id
                WHERE r.propietario_id = ?
                ORDER BY (r.hasta IS NULL) DESC, r.desde DESC, r.id DESC
                """).param(owner.id).query((rs, row) -> new PetLink(rs.getString("id"),
                        rs.getString("mascota_id"), rs.getString("codigo"), rs.getString("nombre"),
                        rs.getString("especie"), instant(rs.getObject("desde", LocalDateTime.class)),
                        instant(rs.getObject("hasta", LocalDateTime.class)))).list();
        return new Detail(summary(owner), owner.address, owner.emergencyName, owner.emergencyPhone,
                instant(owner.archivedAt), pets);
    }

    private Summary summary(Owner owner) {
        return new Summary(owner.id.toString(), owner.firstName, owner.lastName, owner.phone, owner.email,
                instant(owner.registeredAt), owner.archivedAt == null);
    }

    private static OwnerError missing() {
        return new OwnerError(HttpStatus.NOT_FOUND, "PROPIETARIO_NO_ENCONTRADO", "El propietario no existe.", null);
    }

    private static void checkDate(LocalDate value, String field) {
        if (value != null && (value.getYear() < 1000 || value.getYear() > 9998)) {
            throw OwnerError.invalid(field, "Usa una fecha entre los años 1000 y 9998.");
        }
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private static Instant instant(LocalDateTime time) {
        return time == null ? null : time.toInstant(ZoneOffset.UTC);
    }
}
