package com.vetmanager.appointments;

import java.time.LocalDateTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "cita")
class Appointment {
    @jakarta.persistence.Column(name="sucursal_id",updatable=false) long branchId=com.vetmanager.branches.BranchScope.id();
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(name = "mascota_id", nullable = false)
    Long petId;
    @Column(name = "propietario_id")
    Long ownerId;
    @Column(name = "veterinario_id", nullable = false)
    Long vetId;
    @Column(name = "inicio", nullable = false)
    @JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
    LocalDateTime start;
    @Column(name = "fin", nullable = false)
    @JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
    LocalDateTime end;
    @Column(name = "motivo", nullable = false)
    String reason;
    @Column(name = "estado", nullable = false, length = 20)
    String status;
    @Column(name = "creado_por", updatable = false)
    Long createdBy;
    @Column(name = "actualizado_por")
    Long updatedBy;

    protected Appointment() {}
}
