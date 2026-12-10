package com.vetmanager.medical;

import jakarta.persistence.*;

@Entity
@Table(name = "diagnostico")
class Diagnosis {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(name = "consulta_id", nullable = false) long consultationId;
    @Column(name = "catalogo_id", nullable = false) long catalogId;
    @Enumerated(EnumType.STRING)
    @Column(name = "certeza", nullable = false) ConsultationDtos.Certainty certainty;

    protected Diagnosis() {}

    Diagnosis(long consultationId, ConsultationDtos.DiagnosisInput input) {
        this.consultationId = consultationId;
        this.catalogId = input.catalogId();
        this.certainty = input.certainty();
    }
}
