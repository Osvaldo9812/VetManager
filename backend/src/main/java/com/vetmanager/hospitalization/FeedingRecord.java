package com.vetmanager.hospitalization;

import java.math.BigDecimal;
import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonFormat;
record FeedingRecord(String id,Instant occurredAt,Instant recordedAt,String actor,String food,
                     @JsonFormat(shape=JsonFormat.Shape.STRING) BigDecimal amount,String unit,String tolerance,String notes) {}
