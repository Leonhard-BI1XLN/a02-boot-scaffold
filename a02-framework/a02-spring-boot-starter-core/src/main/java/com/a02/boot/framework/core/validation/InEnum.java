package com.a02.boot.framework.core.validation;

import com.a02.boot.framework.common.enums.BasicEnum;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

/**
 * 枚举值校验注解
 * <p>
 * 校验值是否在指定枚举的 code 值范围内
 * 枚举类需要实现 {@link BasicEnum} 接口
 * </p>
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Constraint(validatedBy = InEnumValidator.class)
public @interface InEnum {

    /**
     * 枚举类（必须实现 BasicEnum 接口）
     */
    Class<? extends BasicEnum<?, ?>> value();

    String message() default "值不在允许的范围内";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
