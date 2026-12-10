package com.vetmanager.common.validation;
import java.lang.annotation.*;
import jakarta.validation.*;import jakarta.validation.constraints.*;
@Target({ElementType.FIELD,ElementType.PARAMETER,ElementType.TYPE_USE,ElementType.RECORD_COMPONENT,ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME) @Documented @Constraint(validatedBy={}) @ReportAsSingleViolation
@NotNull @DecimalMin("0") @Digits(integer=DecimalRules.INTEGER_DIGITS,fraction=DecimalRules.QUANTITY_SCALE)
public @interface NonNegativeQuantity {
 String message() default "Valor decimal inválido.";
 Class<?>[] groups() default {};
 Class<? extends Payload>[] payload() default {};
}
