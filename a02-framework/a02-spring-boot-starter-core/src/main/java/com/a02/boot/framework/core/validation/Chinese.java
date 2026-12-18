package com.a02.boot.framework.core.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

/**
 * 中文校验注解
 * <p>
 * 校验字符串是否只包含中文字符
 * </p>
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Constraint(validatedBy = ChineseValidator.class)
public @interface Chinese {

    String message() default "只能输入中文";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
