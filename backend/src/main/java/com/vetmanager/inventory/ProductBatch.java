package com.vetmanager.inventory;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.fasterxml.jackson.annotation.JsonFormat;
public record ProductBatch(String id,String productId,String code,LocalDate expiresAt,String origin,
                           @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal quantity,long version){}
