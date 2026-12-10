package com.vetmanager.sales;
import java.math.BigDecimal;import com.fasterxml.jackson.annotation.JsonFormat;
public record SaleItem(String id,String kind,String productId,String serviceId,String name,String unit,
 @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal quantity,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal price,
 @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal gross,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal discount,
 @JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal total,String discountReason,String prescriptionReference,boolean prescriptionChecked){}
