package com.vetmanager.medical;

/** Vaccine catalog view backed by producto and producto_preventivo. */
record Vaccine(PreventiveDtos.Product product) {
    Vaccine {
        if (product.kind() != PreventiveDtos.Kind.VACUNA) throw new IllegalArgumentException("Se requiere una vacuna.");
    }
}
