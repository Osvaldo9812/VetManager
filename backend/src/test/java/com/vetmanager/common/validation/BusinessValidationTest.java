package com.vetmanager.common.validation;
import java.math.BigDecimal;import com.fasterxml.jackson.databind.ObjectMapper;import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;import static org.assertj.core.api.Assertions.*;
class BusinessValidationTest {
 record AmountValue(@Amount BigDecimal value){} record PositiveAmountValue(@PositiveAmount BigDecimal value){}
 record QuantityValue(@PositiveQuantity BigDecimal value){} record NonNegativeValue(@NonNegativeQuantity BigDecimal value){}
 @Test void sharedContractMatchesServiceAndBeanValidation()throws Exception{
  try(var factory=Validation.buildDefaultValidatorFactory();var input=getClass().getResourceAsStream("/contracts/decimals.json")){
   var validator=factory.getValidator();for(var row:new ObjectMapper().readTree(input)){
    var value=new BigDecimal(row.path("value").asText());String kind=row.path("kind").asText();boolean expected=row.path("valid").asBoolean();
    Object bean=switch(kind){case "amount"->new AmountValue(value);case "positiveAmount"->new PositiveAmountValue(value);case "quantity"->new QuantityValue(value);default->new NonNegativeValue(value);};
    boolean guard=switch(kind){case "amount"->DecimalRules.amount(value,false);case "positiveAmount"->DecimalRules.amount(value,true);case "quantity"->DecimalRules.quantity(value,true);default->DecimalRules.quantity(value,false);};
    assertThat(guard).as("guard %s %s",kind,value).isEqualTo(expected);assertThat(validator.validate(bean).isEmpty()).as("Bean %s %s",kind,value).isEqualTo(expected);
   }
  }
 }
 @Test void versionRejectsStaleAndNegativeWithoutChangingModuleError(){var error=new IllegalStateException("Recarga");assertThatCode(()->BusinessRules.version(2,2,()->error)).doesNotThrowAnyException();assertThatThrownBy(()->BusinessRules.version(2,1,()->error)).isSameAs(error);assertThatThrownBy(()->BusinessRules.version(0,-1,()->error)).isSameAs(error);}
 @Test void nullDecimalsAreRejectedByBothLayers(){assertThat(DecimalRules.quantity(null,true)).isFalse();try(var factory=Validation.buildDefaultValidatorFactory()){assertThat(factory.getValidator().validate(new QuantityValue(null))).isNotEmpty();}}
}
