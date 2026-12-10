package com.vetmanager.hospitalization;

import java.time.Instant;
import java.time.LocalDate;
record DischargeRecord(Instant dischargedAt,String veterinarian,String actor,String condition,
                       String summary,String instructions,LocalDate followUpDate) {}
