package com.vetmanager.security;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Technical access audit; business histories remain in their original transactions. */
@Service
@Profile("mysql")
class SecurityAuditStore {
    private final JdbcClient db;
    SecurityAuditStore(JdbcClient db){this.db=db;}
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void append(Long actor,String action,String module,Long resource,int status,String ip,String trace) {
        db.sql("""
            INSERT INTO seguridad_evento (actor_id,accion,modulo,registro_id,resultado,http_status,ip,trace_id)
            VALUES (:actor,:action,:module,:resource,:result,:status,:ip,:trace)
            """).param("actor",actor,java.sql.Types.BIGINT).param("action",action).param("module",module)
            .param("resource",resource,java.sql.Types.BIGINT).param("result",status<400?"PERMITIDO":"RECHAZADO")
            .param("status",status).param("ip",ip,java.sql.Types.VARCHAR).param("trace",trace,java.sql.Types.VARCHAR).update();
    }
}
