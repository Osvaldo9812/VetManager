package com.vetmanager.hospitalization;

import java.math.BigDecimal;
import java.time.Instant;
record HospitalizationMonitoring(String id,Instant occurredAt,Instant recordedAt,String actor,
                                 BigDecimal weight,BigDecimal temperature,Integer heartRate,Integer respiratoryRate,String notes) {}
