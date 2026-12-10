package com.vetmanager.cash;
import java.math.BigDecimal;import java.time.Instant;import com.fasterxml.jackson.annotation.JsonFormat;
public record CashMovement(String id,String type,String method,boolean cash,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal amount,
 String reason,String paymentId,String refundPaymentId,String actor,Instant recordedAt){}
