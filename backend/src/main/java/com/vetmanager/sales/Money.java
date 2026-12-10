package com.vetmanager.sales;
import java.math.*;
public final class Money{
 private Money(){}public static final BigDecimal MAX=com.vetmanager.common.validation.DecimalRules.MAX_AMOUNT;
 public static BigDecimal amount(BigDecimal value){
  if(!com.vetmanager.common.validation.DecimalRules.amount(value,false))throw new PosError(422,"Usa importes no negativos de hasta dos decimales.");
  return value.setScale(2);
 }
 public static BigDecimal line(BigDecimal quantity,BigDecimal price){
  if(!com.vetmanager.common.validation.DecimalRules.quantity(quantity,true))
   throw new PosError(422,"La cantidad debe ser positiva, con hasta seis decimales.");
  return amount(quantity.multiply(amount(price)).setScale(2,RoundingMode.HALF_UP));
 }
}
