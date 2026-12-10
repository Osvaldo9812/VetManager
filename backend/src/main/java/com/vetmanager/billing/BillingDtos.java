package com.vetmanager.billing;
import java.math.BigDecimal;import java.time.*;import java.util.*;
import com.fasterxml.jackson.annotation.JsonFormat;import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;import jakarta.validation.constraints.*;
final class BillingDtos{
 private BillingDtos(){}
 record FiscalData(@NotBlank @Pattern(regexp="[A-ZÑ&]{3,4}[0-9]{6}[A-Z0-9]{3}")String rfc,@NotBlank @Size(max=254)String name,
  @NotBlank @Pattern(regexp="[0-9]{5}")String postalCode,@NotBlank @Pattern(regexp="[0-9]{3}")String regime){}
 record IssuerInput(@NotNull @Valid FiscalData fiscal,@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason){}
 record ProfileInput(@Positive long ownerId,@NotNull @Valid FiscalData fiscal,@NotBlank @Size(max=4)String usage,
  @Email @Size(max=254)String email,boolean active,@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason){}
 record Issuer(FiscalData fiscal,long version){}
 record Client(String id,String ownerId,FiscalData fiscal,String usage,String email,boolean active,long version){}
 enum TaxDirection{TRANSFER,WITHHOLDING}
 enum Factor{TASA,EXENTO}
 record TaxInput(@NotNull TaxDirection direction,@NotBlank @Pattern(regexp="001|002|003")String tax,@NotNull Factor factor,
  @DecimalMin("0") @DecimalMax("1") @Digits(integer=1,fraction=6)BigDecimal rate){}
 record ConceptInput(@Positive long saleItemId,@NotBlank @Size(max=8)String productServiceKey,@NotBlank @Size(max=8)String unitKey,
  @NotBlank @Pattern(regexp="01|02")String taxObject,@NotNull @DecimalMin("0") @Digits(integer=12,fraction=6)BigDecimal unitValue,
  @NotNull @DecimalMin("0") @Digits(integer=12,fraction=6)BigDecimal discount,
  @NotNull @Size(max=10)List<@NotNull @Valid TaxInput> taxes){}
 record Draft(@NotNull UUID operationId,@Positive long saleId,@Positive long clientId,@NotBlank @Size(max=2)String paymentForm,
  @AssertTrue boolean reviewed,@NotBlank @Size(max=255)String reason,@NotEmpty @Size(max=100)List<@NotNull @Valid ConceptInput> concepts){}
 record Command(@NotNull UUID operationId,@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason){}
 record Cancellation(@NotNull UUID operationId,@Min(0)long expectedVersion,@NotBlank @Pattern(regexp="01|02|03|04")String motive,
  @Pattern(regexp="[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}")String replacementUuid,
  @NotBlank @Size(max=255)String reason){}
 record Invoice(String id,String saleId,String clientId,String environment,String provider,String state,String requestKey,String uuid,
  String providerReference,long version,Instant createdAt,Instant updatedAt){}
 record Operation(String id,String type,String state,String code,String actor,Instant createdAt,Instant completedAt){}
 record Document(String id,String type,String sha256,Instant createdAt){}
 record Event(String id,String type,String code,String actor,Instant createdAt,JsonNode data){}
 record Detail(Invoice invoice,JsonNode snapshot,List<Operation> operations,List<Document> documents,List<Event> events){}
 record Context(String provider,String environment,boolean enabled,boolean productionReady,String notice,Issuer issuer,JsonNode catalogs){}
 record Download(byte[] bytes,String type,boolean test){}
}
