package com.vetmanager.inventory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.*;

final class InventoryDtos{
    private InventoryDtos(){}
    enum Purpose{SALE,CONSUMPTION,DISPOSAL}
    enum ProductState{ACTIVE,INACTIVE,ALL}
    record ProductInput(@NotBlank @Pattern(regexp="[A-Z0-9][A-Z0-9_-]{0,79}")String sku,
                        @NotBlank @Size(max=255)String name,@NotBlank @Size(max=80)String unit,
                        @com.vetmanager.common.validation.NonNegativeQuantity BigDecimal minimum,
                        boolean lotControlled,boolean requiresPrescription,boolean active,
                        @Positive Long categoryId,@Positive Long presentationId,@Min(0)long version,
                        @NotBlank @Size(max=255)String reason,Boolean medication){}
    record CategoryInput(@NotBlank @Size(max=120)String name){}
    record PresentationInput(@NotBlank @Size(max=120)String name,@NotBlank @Size(max=80)String unit,
                             @com.vetmanager.common.validation.PositiveQuantity BigDecimal unitsPerPackage){}
    record BatchInput(@Positive long productId,@NotBlank @Size(max=80)String code,@NotNull LocalDate expiresAt){}
    record Entry(@NotNull UUID operationId,@Positive long productId,@Positive Long batchId,@Positive Long supplierId,
                 @com.vetmanager.common.validation.PositiveQuantity BigDecimal quantity,
                 @NotBlank @Size(max=255)String reason){}
    record Out(@NotNull UUID operationId,@Positive long productId,@Positive Long batchId,@NotNull Purpose purpose,
               @com.vetmanager.common.validation.PositiveQuantity BigDecimal quantity,
               @NotBlank @Size(max=255)String reason){}
    record Allocation(String batchId,String batch,LocalDate expiresAt,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal quantity){}
    record Context(List<ProductCategory> categories,List<ProductPresentation> presentations,List<Supplier> suppliers,LocalDate today,String zone){}
    record Detail(Product product,List<ProductBatch> batches,List<InventoryMovement> movements,List<CatalogEvent> changes){}
    record CatalogEvent(String id,String entity,String entityId,String reason,String actor,java.time.Instant recordedAt,JsonNode before,JsonNode after){}
}
