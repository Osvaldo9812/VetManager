package com.vetmanager.pets;

import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "mascota")
class Pet {
    @jakarta.persistence.Column(name="sucursal_id",updatable=false) long branchId=com.vetmanager.branches.BranchScope.id();
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(name = "codigo", nullable = false, length = 80)
    String code;
    @Column(name = "nombre", nullable = false, length = 255)
    String name;
    @Column(name = "especie_id", nullable = false)
    Long speciesId;
    @Column(name = "raza_id")
    Long breedId;
    @Column(name = "sexo", nullable = false, length = 16)
    String sex;
    @Column(name = "nacimiento")
    LocalDate birthDate;
    @Column(name = "precision_nacimiento", nullable = false, columnDefinition = "ENUM('EXACTA','ESTIMADA','DESCONOCIDA')")
    @Enumerated(EnumType.STRING)
    PetDtos.BirthPrecision birthPrecision;
    @Column(name = "color")
    String color;
    @Column(name = "microchip", columnDefinition = "CHAR(15)")
    String microchip;
    @Column(name = "esterilizada")
    Boolean sterilized;
    @Column(name = "observaciones")
    String notes;
    @Column(name = "alergias")
    String allergies;
    @Column(name = "enfermedades_cronicas")
    String chronicConditions;
    @Column(name = "creado_por", updatable = false)
    Long createdBy;
    @Column(name = "actualizado_por")
    Long updatedBy;
    @Column(name = "archivado_en")
    LocalDateTime archivedAt;

    protected Pet() {}
}
