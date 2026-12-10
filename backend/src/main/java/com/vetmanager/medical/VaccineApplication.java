package com.vetmanager.medical;

/** Immutable vaccine entry backed by aplicacion. */
record VaccineApplication(PreventiveDtos.Application application) {
    VaccineApplication {
        if (application.kind() != PreventiveDtos.Kind.VACUNA) throw new IllegalArgumentException("Se requiere una aplicación de vacuna.");
    }
}
