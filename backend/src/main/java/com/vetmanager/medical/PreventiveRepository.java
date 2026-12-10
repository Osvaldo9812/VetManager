package com.vetmanager.medical;

import java.sql.ResultSet;
import com.vetmanager.branches.BranchScope;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import com.vetmanager.medical.PreventiveDtos.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile("mysql")
class PreventiveRepository {
    private static final String ACCESS = """
            (v.usuario_id=:actor OR EXISTS(SELECT 1 FROM consulta_acceso ca
             WHERE ca.consulta_id=c.id AND ca.usuario_id=:actor AND ca.revocado_en IS NULL))
            """;
    private static final String ROWS = """
            SELECT a.*,p.nombre AS producto,m.id AS mascota_id,m.nombre AS mascota,u.nombre AS profesional,
                   ua.nombre AS autor,l.codigo AS lote,
                   EXISTS(SELECT 1 FROM aplicacion n WHERE n.seguimiento_de_id=a.id) AS seguida
            FROM aplicacion a JOIN consulta c ON c.id=a.consulta_id JOIN mascota m ON m.id=c.mascota_id
            JOIN producto p ON p.id=a.producto_id JOIN veterinario v ON v.id=c.veterinario_id
            JOIN veterinario av ON av.id=a.veterinario_id JOIN usuario u ON u.id=av.usuario_id
            LEFT JOIN usuario ua ON ua.id=a.creado_por LEFT JOIN lote l ON l.id=a.lote_id
            """;
    private final JdbcClient db;
    PreventiveRepository(JdbcClient db) { this.db = db; }

    List<Product> products() {
        return db.sql("""
                SELECT p.id,p.nombre,pp.tipo,pp.fabricante,p.unidad,p.control_lote
                FROM producto p JOIN producto_preventivo pp ON pp.producto_id=p.id
                WHERE p.archivado_en IS NULL ORDER BY p.nombre,p.id
                """).query((rs,n) -> new Product(rs.getString(1),rs.getString(2),Kind.valueOf(rs.getString(3)),
                        rs.getString(4),rs.getString(5),rs.getBoolean(6))).list();
    }

    List<Lot> lots() {
        return db.sql("""
                SELECT l.id,l.producto_id,l.codigo,l.caduca_en,l.tipo FROM lote l
                JOIN producto_preventivo p ON p.producto_id=l.producto_id ORDER BY l.caduca_en,l.id
                """).query((rs,n) -> new Lot(rs.getString(1),rs.getString(2),rs.getString(3),
                        rs.getObject(4,LocalDate.class),rs.getString(5))).list();
    }

    List<Visit> visits(long actor) {
        return db.sql("""
                SELECT c.id,m.nombre,u.nombre FROM consulta c JOIN mascota m ON m.id=c.mascota_id
                JOIN veterinario v ON v.id=c.veterinario_id JOIN usuario u ON u.id=v.usuario_id
                WHERE v.usuario_id=? AND c.cerrado_en IS NULL AND m.archivado_en IS NULL
                AND v.activo AND u.desactivado_en IS NULL AND EXISTS (
                  SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id=ur.rol_id
                  WHERE ur.usuario_id=u.id AND r.codigo='VETERINARIAN')
                ORDER BY c.creado_en DESC,c.id DESC
                """).param(actor).query((rs,n) -> new Visit(rs.getString(1),rs.getString(2),rs.getString(3))).list();
    }

    record VisitLock(long pet, long vet) {}
    VisitLock lockVisit(long id, long actor) {
        db.sql("SELECT v.id FROM consulta c JOIN veterinario v ON v.id=c.veterinario_id WHERE c.id=? AND v.usuario_id=? AND c.sucursal_id=? FOR UPDATE")
                .params(id,actor,BranchScope.id()).query(Long.class).optional()
                .orElseThrow(() -> new MedicalError(403,"Selecciona una consulta a tu cargo."));
        return db.sql("""
                SELECT c.mascota_id,c.veterinario_id FROM consulta c
                JOIN veterinario v ON v.id=c.veterinario_id JOIN usuario u ON u.id=v.usuario_id
                JOIN mascota m ON m.id=c.mascota_id
                WHERE c.id=? AND v.usuario_id=? AND c.cerrado_en IS NULL AND v.activo
                AND m.archivado_en IS NULL AND u.desactivado_en IS NULL AND EXISTS (
                  SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id=ur.rol_id
                  WHERE ur.usuario_id=u.id AND r.codigo='VETERINARIAN') FOR UPDATE
                """).params(id,actor).query((rs,n) -> new VisitLock(rs.getLong(1),rs.getLong(2))).optional()
                .orElseThrow(() -> new MedicalError(403,"Selecciona una consulta abierta a tu cargo con paciente activo."));
    }

    void createProduct(long actor, ProductInput input) {
        db.sql("""
                INSERT INTO producto(sku,nombre,unidad,minimo,control_lote,requiere_receta,creado_por)
                VALUES (?,?,?,0,?,FALSE,?)
                """).params(input.sku(),input.name().strip(),input.unit().strip(),input.lotControlled(),actor).update();
        long id = db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
        db.sql("INSERT INTO producto_preventivo(producto_id,tipo,fabricante) VALUES (?,?,?)")
                .params(id,input.kind().name(),input.manufacturer().strip()).update();
    }

    void createLot(long actor, LotInput input) {
        db.sql("""
                INSERT INTO lote(producto_id,codigo,caduca_en,tipo,creado_por) VALUES (?,?,?,'EXTERNO',?)
                """).params(input.productId(),input.code().strip(),input.expiresAt(),actor).update();
    }

    void requireProduct(long id) {
        db.sql("""
                SELECT p.id FROM producto p JOIN producto_preventivo pp ON pp.producto_id=p.id
                WHERE p.id=? AND p.archivado_en IS NULL FOR UPDATE
                """).param(id).query(Long.class).optional()
                .orElseThrow(() -> new MedicalError(422,"Selecciona un producto preventivo activo."));
    }

    record Predecessor(long pet, long product, Kind kind, LocalDateTime date, boolean followed) {}
    Predecessor predecessor(long id, long actor) {
        return db.sql("""
                SELECT c.mascota_id,a.producto_id,a.tipo,a.aplicado_en,
                  EXISTS(SELECT 1 FROM aplicacion n WHERE n.seguimiento_de_id=a.id)
                FROM aplicacion a JOIN consulta c ON c.id=a.consulta_id
                JOIN veterinario v ON v.id=c.veterinario_id WHERE a.id=:id AND
                """ + ACCESS + " FOR UPDATE").param("id",id).param("actor",actor)
                .query((rs,n) -> new Predecessor(rs.getLong(1),rs.getLong(2),Kind.valueOf(rs.getString(3)),
                        rs.getObject(4,LocalDateTime.class),rs.getBoolean(5))).optional()
                .orElseThrow(() -> new MedicalError(404,"La aplicación anterior no está disponible."));
    }

    long insert(long actor, long vet, Product product, Lot lot, ApplicationInput input) {
        db.sql("""
                INSERT INTO aplicacion(consulta_id,producto_id,lote_id,veterinario_id,tipo,origen,aplicado_en,
                  dosis,unidad,via,proxima_fecha,seguimiento_de_id,creado_por,fabricante,observaciones,sucursal_id)
                VALUES (:visit,:product,:lot,:vet,:kind,:origin,:date,:dose,:unit,:route,:next,:previous,:actor,:manufacturer,:notes,:branch)
                """).param("visit",input.consultationId()).param("product",input.productId())
                .param("lot",input.lotId(),java.sql.Types.BIGINT).param("vet",vet).param("kind",product.kind().name())
                .param("origin",lot != null && lot.origin().equals("PROPIO") ? "PROPIO" : "EXTERNO")
                .param("date",LocalDateTime.ofInstant(input.appliedAt(),ZoneOffset.UTC)).param("dose",input.dose())
                .param("unit",input.unit().strip()).param("route",input.route().strip())
                .param("next",input.nextDate(),java.sql.Types.DATE)
                .param("previous",input.followsId(),java.sql.Types.BIGINT).param("actor",actor)
                .param("branch",BranchScope.id()).param("manufacturer",product.manufacturer()).param("notes",input.notes(),java.sql.Types.VARCHAR).update();
        return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
    }

    List<Application> history(long actor, long pet) {
        return db.sql(ROWS + " WHERE c.mascota_id=:pet AND " + ACCESS + " ORDER BY a.aplicado_en DESC,a.id DESC")
                .param("pet",pet).param("actor",actor).query(this::application).list();
    }

    boolean accessible(long actor, long pet) {
        return db.sql("""
                SELECT EXISTS(SELECT 1 FROM consulta c JOIN veterinario v ON v.id=c.veterinario_id
                WHERE c.mascota_id=:pet AND
                """ + ACCESS + ")").param("pet",pet).param("actor",actor).query(Boolean.class).single();
    }

    List<ScheduleItem> due(long actor, LocalDate from, LocalDate until, boolean overdue, LocalDate today) {
        return db.sql("""
                SELECT a.id,a.tipo,a.producto_id,p.nombre,m.id AS mascota_id,m.nombre AS mascota,a.proxima_fecha
                FROM aplicacion a JOIN consulta c ON c.id=a.consulta_id JOIN mascota m ON m.id=c.mascota_id
                JOIN veterinario v ON v.id=c.veterinario_id JOIN producto p ON p.id=a.producto_id
                WHERE a.proxima_fecha IS NOT NULL AND m.archivado_en IS NULL AND
                """ + ACCESS + """
                AND NOT EXISTS(SELECT 1 FROM aplicacion n WHERE n.seguimiento_de_id=a.id)
                AND (:overdue = TRUE OR a.proxima_fecha >= :from) AND a.proxima_fecha < :until
                ORDER BY a.proxima_fecha,a.id
                """).param("actor",actor).param("from",from).param("until",until).param("overdue",overdue)
                .query((rs,n) -> {
                    LocalDate date=rs.getObject("proxima_fecha",LocalDate.class);
                    return new ScheduleItem(rs.getString("id"),Kind.valueOf(rs.getString("tipo")),rs.getString("producto_id"),rs.getString("nombre"),
                            rs.getString("mascota_id"),rs.getString("mascota"),date,
                            date.isBefore(today) ? "OVERDUE" : date.equals(today) ? "TODAY" : "UPCOMING");
                }).list();
    }

    private Application application(ResultSet rs,int row) throws SQLException {
        return new Application(rs.getString("id"),Kind.valueOf(rs.getString("tipo")),rs.getString("producto"),
                rs.getString("mascota_id"),rs.getString("mascota"),rs.getObject("aplicado_en",LocalDateTime.class).toInstant(ZoneOffset.UTC),
                rs.getString("lote"),rs.getString("fabricante"),rs.getBigDecimal("dosis"),rs.getString("unidad"),
                rs.getString("via"),rs.getString("profesional"),rs.getString("autor"),rs.getObject("proxima_fecha",LocalDate.class),
                rs.getString("observaciones"),rs.getString("seguimiento_de_id"),rs.getBoolean("seguida"));
    }
}
