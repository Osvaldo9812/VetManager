package com.vetmanager.purchases;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.JsonNode;
import com.vetmanager.inventory.Supplier;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
final class PurchaseDtos{
 private PurchaseDtos(){}
 enum State{DRAFT,SUBMITTED,PARTIALLY_RECEIVED,RECEIVED,CANCELLED}
 record LineInput(@Positive long productId,@com.vetmanager.common.validation.PositiveQuantity BigDecimal quantity,
  @com.vetmanager.common.validation.NonNegativeQuantity BigDecimal unitCost){}
 record Draft(@NotNull UUID operationId,@Positive long supplierId,@NotBlank @Pattern(regexp="[A-Z]{3}")String currency,
  @NotNull @Size(max=2000)String notes,@Min(0)long expectedVersion,@NotEmpty @Size(max=100)List<@NotNull @Valid LineInput> lines){}
 record Change(@NotNull UUID operationId,@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason){}
 record ReceiptLine(@Positive long orderLineId,@com.vetmanager.common.validation.PositiveQuantity BigDecimal quantity,
  @com.vetmanager.common.validation.NonNegativeQuantity BigDecimal unitCost,@Size(max=80)String batchCode,LocalDate expiresAt){}
 record Receipt(@NotNull UUID operationId,@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason,
  @NotEmpty @Size(max=100)List<@NotNull @Valid ReceiptLine> lines){}
 record ReturnLine(@Positive long receiptLineId,@com.vetmanager.common.validation.PositiveQuantity BigDecimal quantity){}
 record ReturnInput(@NotNull UUID operationId,@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason,
  @NotEmpty @Size(max=100)List<@NotNull @Valid ReturnLine> lines){}
 record Archive(@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason){}
 record Order(String id,String supplierId,String supplier,String currency,State state,String notes,long version,
  String createdBy,Instant createdAt,Instant updatedAt){}
 record Line(String id,String productId,String product,String sku,String unit,boolean lotControlled,
  @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal quantity,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal unitCost,
  @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal received){}
 record Received(String id,String receiptId,String orderLineId,String productId,String product,String batchId,String batch,LocalDate expiresAt,
  @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal quantity,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal unitCost,
  @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal returned,String movementId,String reason,String actor,Instant recordedAt){}
 record Returned(String id,String receiptLineId,String product,String batch,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal quantity,
  @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal unitCost,String movementId,String reason,String actor,Instant recordedAt){}
 record Event(String id,String type,JsonNode detail,String actor,Instant recordedAt){}
 record Detail(Order order,List<Line> lines,List<Received> receipts,List<Returned> returns,List<Event> events,
  @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal orderedCost,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal receivedCost,
  @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal returnedCost){}
 record ProductOption(String id,String sku,String name,String unit,boolean lotControlled){}
 record Context(List<Supplier> suppliers,List<ProductOption> products,LocalDate today,String zone){}
}
