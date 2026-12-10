package com.vetmanager.medical;

import java.time.Instant;
import java.util.List;

record MedicalRecord(String petId, String patient, boolean archived, String allergies, String chronicConditions,
                     List<MedicalHistory> history, List<TimelineItem> timeline, List<MedicalAttachment> attachments) {
    record TimelineItem(String type, Instant occurredAt, String title, String detail, String author) {}
}
