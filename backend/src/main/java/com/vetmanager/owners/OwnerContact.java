package com.vetmanager.owners;

import java.util.Locale;

final class OwnerContact {

    private OwnerContact() {}

    static String name(String value) {
        String text = optional(value);
        return text == null ? null : text.replaceAll("(?U)\\s+", " ");
    }

    static String optional(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    static String email(String value) {
        String text = optional(value);
        return text == null ? null : text.toLowerCase(Locale.ROOT);
    }

    static String phone(String value, String field) {
        String text = optional(value);
        if (text == null) return null;
        String digits = digits(text);
        if (!text.matches("\\+?[0-9() .-]+") || digits.length() < 7 || digits.length() > 15) {
            throw OwnerError.invalid(field, "Usa un teléfono de 7 a 15 dígitos.");
        }
        return digits;
    }

    static String phoneSearch(String value) {
        if (value == null || !value.matches("\\+?[0-9() .-]+")) return null;
        String digits = digits(value);
        return digits.isEmpty() ? null : "%" + digits + "%";
    }

    static String textSearch(String value) {
        return value == null ? null : "%" + value.replace("!", "!!")
                .replace("%", "!%").replace("_", "!_") + "%";
    }

    private static String digits(String value) {
        return value.replaceAll("[^0-9]", "");
    }
}
