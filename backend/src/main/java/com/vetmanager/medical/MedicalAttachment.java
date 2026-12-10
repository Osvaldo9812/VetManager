package com.vetmanager.medical;

import java.time.Instant;

record MedicalAttachment(String id, String name, String type, int size, Instant recordedAt, String veterinarian) {
    record Download(String name, byte[] bytes) {}

}

final class MedicalError extends RuntimeException {
    final int status;
    MedicalError(int status, String message) {
        super(message);
        this.status = status;
    }
}
