package com.vetmanager.pets;

import java.time.LocalDate;
import java.time.Period;
import org.springframework.http.HttpStatus;

final class PetRules {
    private PetRules() {}

    static String text(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    static String microchip(String value) {
        String chip = text(value);
        if (chip != null && !chip.matches("[0-9]{15}")) {
            throw PetError.invalid("El microchip debe tener 15 dígitos.");
        }
        return chip;
    }

    static PetDtos.Age age(LocalDate birth, LocalDate today) {
        if (birth == null || birth.isAfter(today)) return null;
        Period age = Period.between(birth, today);
        return new PetDtos.Age(age.getYears(), age.getMonths(), age.getDays());
    }

    static void birth(LocalDate date, PetDtos.BirthPrecision precision, LocalDate today) {
        if ((precision == PetDtos.BirthPrecision.DESCONOCIDA) != (date == null)
                || (date != null && (date.getYear() < 1000 || date.isAfter(today)))) {
            throw PetError.invalid("Indica una fecha válida exacta o estimada, o selecciona Desconocida.");
        }
    }

    static String pattern(String value) {
        String term = text(value);
        return "%" + (term == null ? "" : term.replace("!", "!!").replace("%", "!%").replace("_", "!_")) + "%";
    }
}

final class PetError extends RuntimeException {
    final HttpStatus status;
    final String code;
    PetError(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
    static PetError invalid(String message) {
        return new PetError(HttpStatus.UNPROCESSABLE_ENTITY, "MASCOTA_INVALIDA", message);
    }
    static PetError missing() {
        return new PetError(HttpStatus.NOT_FOUND, "MASCOTA_NO_ENCONTRADA", "El registro solicitado no existe.");
    }
    static PetError forbidden() {
        return new PetError(HttpStatus.FORBIDDEN, "ACCESO_DENEGADO", "No tienes acceso a los datos clínicos de este paciente.");
    }
}
