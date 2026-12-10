package com.vetmanager.inventory;

import java.math.BigDecimal;
import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonFormat;
public record InventoryMovement(String id,String operationId,String productId,String batchId,String batch,String type,
                                String product,String sku,String unit,
                                @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal delta,
                                @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal before,
                                @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal after,
                                String reason,String supplier,String applicationId,String actor,Instant recordedAt){}
