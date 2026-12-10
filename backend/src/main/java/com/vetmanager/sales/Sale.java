package com.vetmanager.sales;
import java.math.BigDecimal;import java.time.Instant;import com.fasterxml.jackson.annotation.JsonFormat;
public record Sale(String id,String state,String ownerId,String petId,String customer,String patient,String currency,
 @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal total,long version,String createdBy,Instant createdAt,Instant confirmedAt){}
