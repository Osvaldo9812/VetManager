package com.vetmanager.medical;

import java.time.LocalDateTime;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "consulta")
class Consultation {
    @jakarta.persistence.Column(name="sucursal_id",updatable=false) long branchId=com.vetmanager.branches.BranchScope.id();
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(name = "expediente_id", updatable = false) long recordId;
    @Column(name = "mascota_id", updatable = false) long petId;
    @Column(name = "veterinario_id", updatable = false) long vetId;
    @Column(name = "cita_id", updatable = false) Long appointmentId;
    @Column(name = "creado_por", updatable = false) Long createdBy;
    @Column(name = "actualizado_por") Long updatedBy;
    @Column(name = "motivo") String reason;
    @Column(name = "hallazgos") String examination;
    @Column(name = "evaluacion") String assessment;
    @Column(name = "plan") String treatment;
    @Column(name = "diagnostico_diferencial") String differential;
    @Column(name = "pronostico") String prognosis;
    @Column(name = "signos") @JdbcTypeCode(SqlTypes.JSON) ConsultationDtos.Vitals vitals;
    @Column(name = "peso_registrado_en") @JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME) LocalDateTime weightRecordedAt;
    @Column(name = "peso_registrado_por") Long weightRecordedBy;
    @Column(name = "cerrado_en") @JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME) LocalDateTime closedAt;
    @Version long version;

    protected Consultation() {}
}
