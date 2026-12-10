package com.vetmanager.hospitalization;

import java.math.BigDecimal;
import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonFormat;
record MedicationAdministration(String id,String prescriptionItemId,Instant occurredAt,Instant recordedAt,
                                String actor,String medicine,@JsonFormat(shape=JsonFormat.Shape.STRING) BigDecimal dose,
                                String unit,String route,String notes) {}
