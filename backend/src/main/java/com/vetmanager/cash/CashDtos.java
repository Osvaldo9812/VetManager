package com.vetmanager.cash;
import java.math.BigDecimal;import java.util.*;import com.fasterxml.jackson.annotation.JsonFormat;import jakarta.validation.constraints.*;
public final class CashDtos{
 private CashDtos(){}
 public record RegisterInput(@NotBlank @Size(max=120)String name,boolean active,@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason){}
 public record MethodInput(@NotBlank @Size(max=80)String name,boolean active,@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason){}
 public record Open(@NotNull UUID operationId,@Positive long registerId,@com.vetmanager.common.validation.Amount BigDecimal opening){}
 public record Close(@NotNull UUID operationId,@Min(0)long expectedVersion,@com.vetmanager.common.validation.Amount BigDecimal counted,@Size(max=255)String reason){}
 public enum Direction{DEPOSIT,WITHDRAW}
 public record Manual(@NotNull UUID operationId,@Min(0)long expectedVersion,@NotNull Direction direction,@com.vetmanager.common.validation.PositiveAmount BigDecimal amount,@NotBlank @Size(max=255)String reason){}
 public record PaymentInput(@Positive long methodId,@com.vetmanager.common.validation.PositiveAmount BigDecimal amount,
  @DecimalMin("0") @Digits(integer=12,fraction=2)BigDecimal tendered,@Size(max=120)String reference){}
 public record MethodTotal(String method,boolean cash,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal sales,
  @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal refunds,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal net){}
 public record Cut(CashSession session,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal expectedCash,List<MethodTotal> methods,List<CashMovement> movements){}
 public record Context(List<CashRegister> registers,List<PaymentMethod> methods,CashSession current,String currency){}
}
