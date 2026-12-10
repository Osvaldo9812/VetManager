package com.vetmanager.inventory;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.fasterxml.jackson.annotation.JsonFormat;
public record StockAlert(String type,String productId,String product,String batchId,String batch,LocalDate expiresAt,
                         @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal quantity,String unit){}
