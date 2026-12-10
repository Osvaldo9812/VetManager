package com.vetmanager.medical;

import jakarta.persistence.*;

@Entity
@Table(name = "diagnostico_catalogo")
class DiagnosisCatalog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(name = "codigo", nullable = false) String code;
    @Column(name = "nombre", nullable = false) String name;

    protected DiagnosisCatalog() {}

    DiagnosisCatalog(String code, String name) {
        this.code = code;
        this.name = name;
    }
}
