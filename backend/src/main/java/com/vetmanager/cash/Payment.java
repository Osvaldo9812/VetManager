package com.vetmanager.cash;
import java.math.BigDecimal;import java.time.Instant;import com.fasterxml.jackson.annotation.JsonFormat;
public record Payment(String id,String saleId,String sessionId,String methodId,String method,boolean cash,
 @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal amount,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal tendered,
 @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal change,String reference,String actor,Instant recordedAt){}
