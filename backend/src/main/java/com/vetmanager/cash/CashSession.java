package com.vetmanager.cash;
import java.math.BigDecimal;import java.time.Instant;import com.fasterxml.jackson.annotation.JsonFormat;
public record CashSession(String id,String registerId,String register,String cashierId,String cashier,String currency,String state,
 @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal opening,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal counted,
 @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal expectedAtClose,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal difference,
 String closeReason,long version,Instant openedAt,Instant closedAt){}
