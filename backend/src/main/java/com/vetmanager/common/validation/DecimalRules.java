package com.vetmanager.common.validation;

import java.math.BigDecimal;
/** Exact decimal policy shared by service guards and composed Bean Validation constraints. */
public final class DecimalRules {
 public static final int INTEGER_DIGITS=12,MONEY_SCALE=2,QUANTITY_SCALE=6;
 public static final BigDecimal MAX_AMOUNT=new BigDecimal("999999999999.99");
 public static final BigDecimal MAX_QUANTITY=new BigDecimal("999999999999.999999");
 private DecimalRules() {}
 public static boolean amount(BigDecimal value,boolean positive){return valid(value,MONEY_SCALE,MAX_AMOUNT,positive);}
 public static boolean quantity(BigDecimal value,boolean positive){return valid(value,QUANTITY_SCALE,MAX_QUANTITY,positive);}
 private static boolean valid(BigDecimal value,int scale,BigDecimal max,boolean positive){return value!=null&&(positive?value.signum()>0:value.signum()>=0)&&value.scale()<=scale&&value.compareTo(max)<=0;}
}
