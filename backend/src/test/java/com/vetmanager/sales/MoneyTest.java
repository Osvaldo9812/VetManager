package com.vetmanager.sales;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
class MoneyTest{
 @Test void roundsFractionalUnitsToCentsWithHalfUp(){
  assertThat(Money.line(new BigDecimal("0.5"),new BigDecimal("0.01"))).isEqualByComparingTo("0.01");
  assertThat(Money.line(new BigDecimal("3.333333"),new BigDecimal("1.25"))).isEqualByComparingTo("4.17");
 }
 @Test void rejectsOverflowAndExcessPrecision(){
  assertThatThrownBy(()->Money.amount(new BigDecimal("1.001"))).isInstanceOf(PosError.class);
  assertThatThrownBy(()->Money.line(new BigDecimal("1000000"),new BigDecimal("10000000"))).isInstanceOf(PosError.class);
 }
}
