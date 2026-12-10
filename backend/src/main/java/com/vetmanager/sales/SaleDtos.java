package com.vetmanager.sales;
import java.math.BigDecimal;import java.time.Instant;import java.util.*;
import com.fasterxml.jackson.annotation.JsonFormat;import com.fasterxml.jackson.databind.JsonNode;
import com.vetmanager.cash.*;import com.vetmanager.cash.CashDtos.PaymentInput;import jakarta.validation.Valid;import jakarta.validation.constraints.*;
final class SaleDtos{
 private SaleDtos(){}
 enum Kind{PRODUCT,SERVICE}
 record Item(@NotNull Kind kind,@Positive long catalogId,@com.vetmanager.common.validation.PositiveQuantity BigDecimal quantity,
  @com.vetmanager.common.validation.Amount BigDecimal discount,@Size(max=255)String discountReason,
  @Size(max=120)String prescriptionReference,boolean prescriptionChecked){}
 record Draft(@NotNull UUID operationId,@Min(0)long expectedVersion,@Positive Long ownerId,@Positive Long petId,
  @NotBlank @Size(max=255)String reason,@NotEmpty @Size(max=100)List<@NotNull @Valid Item> items){}
 record Checkout(@NotNull UUID operationId,@Min(0)long expectedVersion,@Positive long sessionId,
  @NotNull @Size(max=10)List<@NotNull @Valid PaymentInput> payments){}
 record Change(@NotNull UUID operationId,@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason){}
 record PhysicalReturn(@Positive long allocationId,@com.vetmanager.common.validation.PositiveQuantity BigDecimal received,
  @com.vetmanager.common.validation.NonNegativeQuantity BigDecimal restock,boolean fit){}
 record RefundInput(@NotNull UUID operationId,@Min(0)long expectedVersion,@Positive long sessionId,
  @NotBlank @Size(max=255)String reason,@NotNull @Size(max=1000)List<@NotNull @Valid PhysicalReturn> returns){}
 record ProductOption(String id,String sku,String name,String unit,boolean requiresPrescription,
  @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal price,long version){}
 record ServiceOption(String id,String code,String name,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal price,boolean active,long version){}
 record PriceInput(@com.vetmanager.common.validation.Amount BigDecimal price,@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason){}
 record ServiceInput(@NotBlank @Pattern(regexp="[A-Z0-9][A-Z0-9_-]{0,79}")String code,@NotBlank @Size(max=160)String name,
  @com.vetmanager.common.validation.Amount BigDecimal price,boolean active,@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason){}
 record Customer(String id,String name){}
 record Patient(String id,String name){}
 record Context(List<ProductOption> products,List<ServiceOption> services,List<PaymentMethod> methods,CashSession current,String currency){}
 record Allocation(String id,String itemId,String productId,String batchId,String product,String batch,java.time.LocalDate expiresAt,
  @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal quantity,String movementId){}
 record Returned(String allocationId,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal received,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal restocked,String movementId){}
 record Event(String id,String type,JsonNode detail,String actor,Instant recordedAt){}
 record Detail(Sale sale,List<SaleItem> items,List<Payment> payments,List<Allocation> allocations,Refund refund,List<Returned> returns,List<Event> events){}
}
