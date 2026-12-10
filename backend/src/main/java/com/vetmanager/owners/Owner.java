package com.vetmanager.owners;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "propietario")
class Owner {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "nombre", nullable = false, length = 120)
    String firstName;

    @Column(name = "apellidos", nullable = false, length = 160)
    String lastName;

    @Column(name = "telefono", length = 15)
    String phone;

    @Column(name = "correo", length = 254)
    String email;

    @Column(name = "direccion", length = 255)
    String address;

    @Column(name = "emergencia_nombre", length = 160)
    String emergencyName;

    @Column(name = "emergencia_telefono", length = 15)
    String emergencyPhone;

    @Column(name = "creado_en", nullable = false, updatable = false)
    LocalDateTime registeredAt;

    @Column(name = "creado_por", updatable = false)
    Long createdBy;

    @Column(name = "actualizado_por")
    Long updatedBy;

    @Column(name = "archivado_en")
    LocalDateTime archivedAt;

    protected Owner() {}
}
