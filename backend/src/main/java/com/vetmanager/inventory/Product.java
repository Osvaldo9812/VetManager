package com.vetmanager.inventory;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonFormat;
public record Product(String id,String sku,String name,String unit,
                      @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal minimum,
                      boolean lotControlled,boolean requiresPrescription,boolean active,String categoryId,String presentationId,
                      long version,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal total,
                      @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal available,Boolean medication){}
