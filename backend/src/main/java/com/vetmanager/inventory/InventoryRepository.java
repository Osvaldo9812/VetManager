package com.vetmanager.inventory;

import java.math.BigDecimal;
import com.vetmanager.branches.BranchScope;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vetmanager.inventory.InventoryDtos.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile("mysql")
class InventoryRepository{
    private static final String PRODUCTS="""
            SELECT p.*,COALESCE(SUM(e.cantidad),0) AS total,
             COALESCE(SUM(CASE WHEN p.archivado_en IS NULL AND (l.caduca_en IS NULL OR l.caduca_en>=:today) THEN e.cantidad ELSE 0 END),0) AS disponible
            FROM producto p LEFT JOIN lote l ON l.producto_id=p.id AND l.tipo IN ('PROPIO','SIN_LOTE')
            LEFT JOIN existencia e ON e.lote_id=l.id AND e.sucursal_id=:branch
            """;
    private static final String MOVEMENTS="""
            SELECT m.*,l.codigo AS lote,u.nombre AS actor FROM movimiento_stock m
            JOIN lote l ON l.id=m.lote_id JOIN usuario u ON u.id=m.creado_por
            """;
    private final JdbcClient db;
    private final ObjectMapper json;
    InventoryRepository(JdbcClient db,ObjectMapper json){this.db=db;this.json=json;}

    void lockActor(long actor){
        db.sql("SELECT id FROM usuario WHERE id=? AND desactivado_en IS NULL FOR UPDATE").param(actor).query(Long.class)
                .optional().orElseThrow(()->new InventoryException(403,"La cuenta responsable debe estar activa."));
    }
    void lockProduct(long product){
        db.sql("SELECT id FROM producto WHERE id=? FOR UPDATE").param(product).query(Long.class).optional()
                .orElseThrow(()->new InventoryException(404,"Producto no encontrado."));
    }
    Product product(long id,LocalDate today){
        return db.sql(PRODUCTS+" WHERE p.id=:id GROUP BY p.id").param("today",today).param("branch",BranchScope.id()).param("id",id)
                .query(this::productRow).optional().orElseThrow(()->new InventoryException(404,"Producto no encontrado."));
    }
    List<Product> products(String q,ProductState state,int page,boolean export,LocalDate today){
        return db.sql(PRODUCTS+"""
                WHERE (p.nombre LIKE :q ESCAPE '!' OR p.sku LIKE :q ESCAPE '!')
                  AND (:state='ALL' OR (:state='ACTIVE' AND p.archivado_en IS NULL) OR (:state='INACTIVE' AND p.archivado_en IS NOT NULL))
                GROUP BY p.id ORDER BY p.nombre,p.id
                """+(export?"":" LIMIT 21 OFFSET :offset")).param("today",today).param("branch",BranchScope.id()).param("q",pattern(q)).param("state",state.name())
                .params(export?java.util.Map.of():java.util.Map.of("offset",page*20)).query(this::productRow).list();
    }
    private String pattern(String text){
        return "%"+(text==null?"":text.strip().replace("!","!!").replace("%","!%").replace("_","!_"))+"%";
    }
    List<ProductCategory> categories(){
        return db.sql("SELECT id,nombre FROM producto_categoria ORDER BY nombre,id")
                .query((rs,n)->new ProductCategory(rs.getString(1),rs.getString(2))).list();
    }
    void category(long actor,CategoryInput input){
        db.sql("INSERT INTO producto_categoria(nombre,creado_por) VALUES (?,?)").params(input.name().strip(),actor).update();
    }
    List<ProductPresentation> presentations(){
        return db.sql("SELECT id,nombre,unidad,unidades_envase FROM producto_presentacion ORDER BY nombre,id")
                .query((rs,n)->new ProductPresentation(rs.getString(1),rs.getString(2),rs.getString(3),rs.getBigDecimal(4))).list();
    }
    void presentation(long actor,PresentationInput input){
        db.sql("INSERT INTO producto_presentacion(nombre,unidad,unidades_envase,creado_por) VALUES (?,?,?,?)")
                .params(input.name().strip(),input.unit().strip(),input.unitsPerPackage(),actor).update();
    }
    List<Supplier> suppliers(){
        return db.sql("SELECT * FROM proveedor ORDER BY nombre,id").query(this::supplierRow).list();
    }
    Supplier supplier(long id,boolean lock){
        return db.sql("SELECT * FROM proveedor WHERE id=?"+(lock?" FOR UPDATE":"")).param(id).query(this::supplierRow).optional()
                .orElseThrow(()->new InventoryException(422,"Proveedor no encontrado."));
    }
    long supplier(long actor,Long id,SupplierInput input){
        if(id==null){
            db.sql("INSERT INTO proveedor(nombre,telefono,correo,direccion,activo,creado_por,actualizado_por) VALUES (?,?,?,?,?,?,?)")
                    .params(input.name().strip(),blank(input.phone()),blank(input.email()),blank(input.address()),input.active(),actor,actor).update();
            return lastId();
        }
        int rows=db.sql("""
                UPDATE proveedor SET nombre=?,telefono=?,correo=?,direccion=?,activo=?,actualizado_por=?,version=version+1
                WHERE id=? AND version=?
                """).params(input.name().strip(),blank(input.phone()),blank(input.email()),blank(input.address()),input.active(),actor,id,input.version()).update();
        if(rows!=1)throw new InventoryException(409,"El proveedor cambió. Recarga el catálogo.");
        return id;
    }
    long create(long actor,ProductInput input){
        db.sql("""
                INSERT INTO producto(sku,nombre,unidad,minimo,control_lote,requiere_receta,archivado_en,categoria_id,presentacion_id,creado_por,actualizado_por,es_medicamento)
                VALUES (:sku,:name,:unit,:minimum,:controlled,:rx,:archived,:category,:presentation,:actor,:actor,:medication)
                """).param("sku",input.sku()).param("name",input.name().strip()).param("unit",input.unit().strip())
                .param("medication",input.medication(),java.sql.Types.BOOLEAN).param("minimum",input.minimum()).param("controlled",input.lotControlled()).param("rx",input.requiresPrescription())
                .param("archived",input.active()?null:LocalDateTime.now(ZoneOffset.UTC),java.sql.Types.TIMESTAMP)
                .param("category",input.categoryId(),java.sql.Types.BIGINT).param("presentation",input.presentationId(),java.sql.Types.BIGINT)
                .param("actor",actor).update();
        return lastId();
    }
    void update(long actor,long id,ProductInput input){
        db.sql("""
                UPDATE producto SET nombre=:name,unidad=:unit,minimo=:minimum,control_lote=:controlled,requiere_receta=:rx,es_medicamento=:medication,
                  archivado_en=CASE WHEN :active THEN NULL ELSE COALESCE(archivado_en,UTC_TIMESTAMP(6)) END,
                  categoria_id=:category,presentacion_id=:presentation,actualizado_por=:actor,version=version+1 WHERE id=:id
                """).param("name",input.name().strip()).param("unit",input.unit().strip()).param("minimum",input.minimum())
                .param("medication",input.medication(),java.sql.Types.BOOLEAN).param("controlled",input.lotControlled()).param("rx",input.requiresPrescription()).param("active",input.active())
                .param("category",input.categoryId(),java.sql.Types.BIGINT).param("presentation",input.presentationId(),java.sql.Types.BIGINT)
                .param("actor",actor).param("id",id).update();
    }
    boolean hasHistory(long product){
        return db.sql("SELECT EXISTS(SELECT 1 FROM movimiento_stock WHERE producto_id=?) OR EXISTS(SELECT 1 FROM aplicacion WHERE producto_id=?)")
                .params(product,product).query(Boolean.class).single();
    }
    void audit(long actor,String entity,long id,Object before,Object after,String reason){
        db.sql("INSERT INTO inventario_catalogo_evento(entidad,entidad_id,antes,despues,motivo,creado_por) VALUES (?,?,?,?,?,?)")
                .params(entity,id,before==null?null:encode(before),encode(after),reason.strip(),actor).update();
    }
    List<CatalogEvent> changes(long product){
        return db.sql("""
                SELECT e.*,u.nombre AS actor FROM inventario_catalogo_evento e JOIN usuario u ON u.id=e.creado_por
                WHERE e.entidad='PRODUCT' AND e.entidad_id=? ORDER BY e.id DESC LIMIT 50
                """).param(product).query((rs,n)->new CatalogEvent(rs.getString("id"),rs.getString("entidad"),rs.getString("entidad_id"),
                        rs.getString("motivo"),rs.getString("actor"),instant(rs,"creado_en"),decode(rs.getString("antes")),decode(rs.getString("despues")))).list();
    }
    List<ProductBatch> batches(long product){
        return db.sql("""
                SELECT l.*,COALESCE(e.cantidad,0) AS cantidad,COALESCE(e.version,0) AS saldo_version
                FROM lote l LEFT JOIN existencia e ON e.lote_id=l.id AND e.sucursal_id=? WHERE l.producto_id=? AND l.tipo IN ('PROPIO','SIN_LOTE')
                ORDER BY l.caduca_en IS NULL,l.caduca_en,l.id
                """).params(BranchScope.id(),product).query((rs,n)->new ProductBatch(rs.getString("id"),rs.getString("producto_id"),rs.getString("codigo"),
                        rs.getObject("caduca_en",LocalDate.class),rs.getString("tipo"),rs.getBigDecimal("cantidad"),rs.getLong("saldo_version"))).list();
    }
    ProductBatch batch(long product,long batch){
        return batches(product).stream().filter(item->item.id().equals(Long.toString(batch))).findFirst()
                .orElseThrow(()->new InventoryException(422,"El lote no pertenece a las existencias propias de este producto."));
    }
    long createBatch(long actor,BatchInput input){
        db.sql("INSERT INTO lote(producto_id,codigo,caduca_en,tipo,creado_por) VALUES (?,?,?,'PROPIO',?)")
                .params(input.productId(),input.code().strip(),input.expiresAt(),actor).update();
        long id=lastId();ensureBalance(id);return id;
    }
    long noLot(long actor,long product){
        var existing=db.sql("SELECT id FROM lote WHERE producto_id=? AND tipo='SIN_LOTE' ORDER BY id LIMIT 1")
                .param(product).query(Long.class).optional();
        if(existing.isPresent())return existing.get();
        db.sql("INSERT INTO lote(producto_id,codigo,tipo,creado_por) VALUES (?,'SIN_LOTE','SIN_LOTE',?)").params(product,actor).update();
        long id=lastId();ensureBalance(id);return id;
    }
    void ensureBalance(long batch){db.sql("INSERT IGNORE INTO existencia(lote_id,sucursal_id,cantidad) VALUES (?,?,0)").params(batch,BranchScope.id()).update();}
    ProductBatch lockBalance(long product,long batch){
        batch(product,batch);ensureBalance(batch);
        db.sql("SELECT lote_id FROM existencia WHERE lote_id=? AND sucursal_id=? FOR UPDATE").params(batch,BranchScope.id()).query(Long.class).single();
        return batch(product,batch);
    }
    void balance(long batch,BigDecimal after){
        db.sql("UPDATE existencia SET cantidad=?,version=version+1 WHERE lote_id=? AND sucursal_id=?").params(after,batch,BranchScope.id()).update();
    }
    record Operation(String type,String hash,long actor){}
    Optional<Operation> operation(UUID id){
        return db.sql("SELECT tipo,huella,creado_por FROM inventario_operacion WHERE id=?").param(id.toString())
                .query((rs,n)->new Operation(rs.getString(1),rs.getString(2),rs.getLong(3))).optional();
    }
    void operation(UUID id,long actor,String type,String hash){
        db.sql("INSERT INTO inventario_operacion(id,tipo,huella,creado_por) VALUES (?,?,?,?)").params(id.toString(),type,hash,actor).update();
    }
    List<InventoryMovement> operationMovements(UUID operation){
        return db.sql(MOVEMENTS+" WHERE m.operacion_id=? AND m.sucursal_id=? ORDER BY m.id").params(operation.toString(),BranchScope.id()).query(this::movementRow).list();
    }
    Optional<String> clinicalOperation(long application){
        return db.sql("SELECT operacion_id FROM movimiento_stock WHERE aplicacion_id=?").param(application).query(String.class).optional();
    }
    void movement(UUID operation,long actor,Product product,ProductBatch batch,String type,BigDecimal delta,BigDecimal after,String reason,Supplier supplier,Long application){
        db.sql("""
                INSERT INTO movimiento_stock(operacion_id,producto_id,lote_id,tipo,delta,antes,despues,motivo,producto_nombre,sku,unidad,
                  proveedor_id,proveedor_nombre,aplicacion_id,creado_por,sucursal_id)
                VALUES (:operation,:product,:batch,:type,:delta,:before,:after,:reason,:name,:sku,:unit,:supplier,:supplierName,:application,:actor,:branch)
                """).param("operation",operation.toString()).param("product",Long.parseLong(product.id())).param("batch",Long.parseLong(batch.id()))
                .param("type",type).param("delta",delta).param("before",batch.quantity()).param("after",after).param("reason",reason.strip())
                .param("name",product.name()).param("sku",product.sku()).param("unit",product.unit())
                .param("supplier",supplier==null?null:Long.parseLong(supplier.id()),java.sql.Types.BIGINT)
                .param("supplierName",supplier==null?null:supplier.name(),java.sql.Types.VARCHAR)
                .param("application",application,java.sql.Types.BIGINT).param("actor",actor).param("branch",BranchScope.id()).update();
    }
    List<InventoryMovement> movements(Long product,Long batch,int page,int limit){
        return db.sql(MOVEMENTS+"""
                WHERE m.sucursal_id=:branch AND (:product IS NULL OR m.producto_id=:product) AND (:batch IS NULL OR m.lote_id=:batch)
                ORDER BY m.id DESC LIMIT :limit OFFSET :offset
                """).param("product",product,java.sql.Types.BIGINT).param("batch",batch,java.sql.Types.BIGINT)
                .param("branch",BranchScope.id()).param("limit",limit).param("offset",page*20).query(this::movementRow).list();
    }
    List<StockAlert> alerts(LocalDate today,int days){
        var result=new java.util.ArrayList<StockAlert>();
        for(Product product:products("",ProductState.ALL,0,true,today)){
            if(product.active()&&product.available().compareTo(product.minimum())<0)
                result.add(new StockAlert("LOW_STOCK",product.id(),product.name(),null,null,null,product.available(),product.unit()));
            for(ProductBatch batch:batches(Long.parseLong(product.id()))){
                if(batch.quantity().signum()<=0||batch.expiresAt()==null)continue;
                if(batch.expiresAt().isBefore(today))result.add(new StockAlert("EXPIRED",product.id(),product.name(),batch.id(),batch.code(),batch.expiresAt(),batch.quantity(),product.unit()));
                else if(!batch.expiresAt().isAfter(today.plusDays(days)))result.add(new StockAlert("EXPIRING",product.id(),product.name(),batch.id(),batch.code(),batch.expiresAt(),batch.quantity(),product.unit()));
            }
        }
        return result;
    }
    private Product productRow(ResultSet rs,int row)throws SQLException{
        return new Product(rs.getString("id"),rs.getString("sku"),rs.getString("nombre"),rs.getString("unidad"),
                rs.getBigDecimal("minimo"),rs.getBoolean("control_lote"),rs.getBoolean("requiere_receta"),rs.getObject("archivado_en")==null,
                rs.getString("categoria_id"),rs.getString("presentacion_id"),rs.getLong("version"),rs.getBigDecimal("total"),rs.getBigDecimal("disponible"),rs.getObject("es_medicamento",Boolean.class));
    }
    private Supplier supplierRow(ResultSet rs,int row)throws SQLException{
        return new Supplier(rs.getString("id"),rs.getString("nombre"),rs.getString("telefono"),rs.getString("correo"),rs.getString("direccion"),rs.getBoolean("activo"),rs.getLong("version"));
    }
    private InventoryMovement movementRow(ResultSet rs,int row)throws SQLException{
        return new InventoryMovement(rs.getString("id"),rs.getString("operacion_id"),rs.getString("producto_id"),rs.getString("lote_id"),rs.getString("lote"),rs.getString("tipo"),
                rs.getString("producto_nombre"),rs.getString("sku"),rs.getString("unidad"),rs.getBigDecimal("delta"),rs.getBigDecimal("antes"),rs.getBigDecimal("despues"),
                rs.getString("motivo"),rs.getString("proveedor_nombre"),rs.getString("aplicacion_id"),rs.getString("actor"),instant(rs,"creado_en"));
    }
    String encode(Object data){
        try{return json.writeValueAsString(data);}catch(JsonProcessingException ex){throw new IllegalStateException("No se pudo guardar la auditoría de inventario.",ex);}
    }
    private JsonNode decode(String data){
        if(data==null)return null;
        try{return json.readTree(data);}catch(JsonProcessingException ex){throw new IllegalStateException("No se pudo leer la auditoría de inventario.",ex);}
    }
    private static String blank(String value){return value==null||value.isBlank()?null:value.strip();}
    private static Instant instant(ResultSet rs,String field)throws SQLException{return rs.getObject(field,LocalDateTime.class).toInstant(ZoneOffset.UTC);}
    private long lastId(){return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();}
}
