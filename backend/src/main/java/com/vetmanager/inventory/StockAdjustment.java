package com.vetmanager.inventory;

import java.math.BigDecimal;
import java.util.UUID;
import jakarta.validation.constraints.*;
public record StockAdjustment(@NotNull UUID operationId,@Positive long productId,@Positive long batchId,
                              @NotNull @DecimalMin("0") @Digits(integer=12,fraction=6)BigDecimal counted,
                              @Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason){}
