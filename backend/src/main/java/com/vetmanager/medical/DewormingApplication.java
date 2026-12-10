package com.vetmanager.medical;

/** Immutable deworming entry backed by aplicacion. */
record DewormingApplication(PreventiveDtos.Application application) {
    DewormingApplication {
        if (application.kind() != PreventiveDtos.Kind.DESPARASITACION) throw new IllegalArgumentException("Se requiere desparasitación.");
    }
}
