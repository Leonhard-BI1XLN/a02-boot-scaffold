package com.a02.boot.framework.web.exception;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.common.enums.ResponseEnum;
import com.a02.boot.framework.core.exception.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;
import java.util.stream.Stream;

/**
 * 全局异常处理类
 */
@Slf4j
@Order(10)
@RestControllerAdvice
public class GlobalExceptionHandler {


    /**
     * 处理参数验证异常
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ApiResponse<Map<String, String>> handleValidationException(
            MethodArgumentNotValidException ex) {
        String message = validationMessage(ex.getBindingResult(), "参数校验失败");
        log.warn("参数校验异常: {}", message);
        return ApiResponse.failed(ResponseEnum.BAD_REQUEST.getCode(), message);
    }

    /**
     * 处理请求参数绑定异常
     */
    @ExceptionHandler(BindException.class)
    public ApiResponse<Map<String, String>> handleBindException(BindException ex) {
        String message = validationMessage(ex.getBindingResult(), "参数绑定失败");
        log.warn("参数绑定异常: {}", message);
        return ApiResponse.failed(ResponseEnum.BAD_REQUEST.getCode(), message);
    }

    /**
     * 处理业务异常
     */
    @ExceptionHandler(BizException.class)
    public ApiResponse<Void> handleBizException(BizException ex) {
        log.warn("业务异常: {}", ex.getMessage());
        return ApiResponse.failed(ex.getCode(), ex.getMessage());
    }


    /**
     * 处理运行时异常
     */
    @ExceptionHandler(RuntimeException.class)
    public ApiResponse<Void> handleRuntimeException(RuntimeException ex) {
        log.warn("运行时异常: {}", ex.getMessage());
        return ApiResponse.failed(ResponseEnum.INTERNAL_SERVER_ERROR);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ApiResponse<Void> handleNoResourceFoundException(NoResourceFoundException ex) {
        log.warn("资源未找到: {}", ex.getMessage());
        return ApiResponse.failed(ResponseEnum.NOT_FOUND);
    }

    /**
     * 处理非法参数异常
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ApiResponse<Void> handleIllegalArgumentException(IllegalArgumentException ex) {
        log.warn("非法参数异常: {}", ex.getMessage());
        return ApiResponse.failed(ResponseEnum.BAD_REQUEST.getCode(), ex.getMessage());
    }

    /**
     * 处理其他未知异常
     */
    @ExceptionHandler(Exception.class)
    public ApiResponse<Void> handleGenericException(Exception ex) {
        log.error("系统异常: {}", ex.getMessage(), ex);
        return ApiResponse.failed(ResponseEnum.INTERNAL_SERVER_ERROR);
    }
    
    /**
     * 处理必填请求体缺失或内容无法解析的情况。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ApiResponse<Void> handleUnreadableBody() {
        return ApiResponse.failed(ResponseEnum.BAD_REQUEST);
    }

    private static String validationMessage(BindingResult result, String fallback) {
        return Stream.concat(result.getFieldErrors().stream(), result.getGlobalErrors().stream())
                .map(ObjectError::getDefaultMessage)
                .filter(StringUtils::hasText)
                .findFirst()
                .orElse(fallback);
    }
}
