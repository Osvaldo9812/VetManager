package com.vetmanager.branches;
import com.vetmanager.common.validation.BusinessRuleException;
import org.springframework.context.annotation.Profile;import org.springframework.jdbc.core.simple.JdbcClient;import org.springframework.stereotype.Component;
/** Lock order for opening cash: actor -> branch -> register. Must join the caller transaction. */
@Component @Profile("mysql")
public class BranchGuard {
 private final JdbcClient db;public BranchGuard(JdbcClient db){this.db=db;}
 public void lockActive(){boolean active=db.sql("SELECT activo FROM sucursal WHERE id=? FOR UPDATE").param(BranchScope.id()).query(Boolean.class).optional().orElse(false);if(!active)throw new BusinessRuleException(409,"SUCURSAL_INACTIVA","La sucursal está inactiva. No se puede abrir una caja.");}
}
