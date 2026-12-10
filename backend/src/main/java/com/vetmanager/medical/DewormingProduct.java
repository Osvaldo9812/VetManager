package com.vetmanager.medical;

/** Deworming catalog view backed by the shared product identity. */
record DewormingProduct(PreventiveDtos.Product product) {
    DewormingProduct {
        if (product.kind() != PreventiveDtos.Kind.DESPARASITACION) throw new IllegalArgumentException("Se requiere un antiparasitario.");
    }
}
