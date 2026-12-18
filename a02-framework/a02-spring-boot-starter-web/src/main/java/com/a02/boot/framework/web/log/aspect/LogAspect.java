package com.a02.boot.framework.web.log.aspect;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.lang.UUID;
import com.a02.boot.framework.common.constants.CommonConstants;
import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.core.utils.IPUtils;
import com.a02.boot.framework.web.log.annotation.WebLog;
import com.a02.boot.framework.web.log.entity.ApiLog;
import com.a02.boot.framework.web.log.event.WebLogEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID_HEADER;

/**
 * 操作日志记录处理。
 */
@Aspect
@Component
@Order(1)
@RequiredArgsConstructor
public class LogAspect {

    private static final Logger log = LoggerFactory.getLogger(LogAspect.class);

    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 请求参数 / 响应体 / 异常信息写入日志的最大长度，超出部分截断并补省略号
     */
    private static final int MAX_CONTENT_LENGTH = 2000;

    public static final Set<String> EXCLUDE_PROPERTIES = Set.of(
            "password", "oldPassword", "newPassword", "confirmPassword", "token", "secret"
    );

    private static final ThreadLocal<Long> START_TIME = new ThreadLocal<>();

    @Before("@annotation(webLog)")
    public void doBefore(JoinPoint joinPoint, WebLog webLog) {
        START_TIME.set(System.currentTimeMillis());
    }

    @AfterReturning(pointcut = "@annotation(webLog)", returning = "jsonResult")
    public void doAfterReturning(JoinPoint joinPoint, WebLog webLog, Object jsonResult) {
        handleWebLog(joinPoint, webLog, null, jsonResult);
    }

    @AfterThrowing(pointcut = "@annotation(webLog)", throwing = "e")
    public void doAfterThrowing(JoinPoint joinPoint, WebLog webLog, Exception e) {
        handleWebLog(joinPoint, webLog, e, null);
    }

    protected void handleWebLog(final JoinPoint joinPoint, WebLog webLog, final Exception e, Object jsonResult) {
        try {
            ApiLog apiLog = new ApiLog();
            apiLog.setUniqueId(UUID.fastUUID().toString());
            apiLog.setStatus(0);
            apiLog.setRequest("");
            apiLog.setResponse("");

            HttpServletRequest request = currentRequest();

            String traceId = MDC.get(CommonConstants.TRACE_ID);
            if (traceId == null || traceId.isBlank()) {
                traceId = resolveTraceId(request);
            }
            apiLog.setTraceId(traceId);
            apiLog.setIp(request != null ? IPUtils.getIpAddr(request) : "-");
            apiLog.setUrl(request != null ? request.getRequestURI() : "-");
            apiLog.setHttpMethod(request != null ? request.getMethod() : "-");

            try {
                if (StpUtil.isLogin()) {
                    apiLog.setOperator(StpUtil.getLoginIdAsLong());
                }
            } catch (Exception ignored) {
                // 未接入 Sa-Token 或当前请求没有认证上下文时，操作人留空
            }

            String className = joinPoint.getTarget().getClass().getName();
            String methodName = joinPoint.getSignature().getName();
            apiLog.setMethod(className + "." + methodName + "()");

            apiLog.setTitle(webLog.title());
            apiLog.setOperatorType(webLog.operatorType().toString());
            apiLog.setBusinessType(webLog.businessType().toString());

            if (webLog.isSaveRequestData()) {
                apiLog.setRequest(formatParams(joinPoint, webLog.excludeParamNames()));
            }

            if (webLog.isSaveResponseData() && jsonResult != null) {
                apiLog.setResponse(truncate(maskSensitiveJson(toJson(jsonResult)), MAX_CONTENT_LENGTH));
            }

            if (e != null) {
                apiLog.setStatus(1);
                apiLog.setErrorMsg(truncate(ExceptionUtil.getMessage(e), MAX_CONTENT_LENGTH));
            } else if (jsonResult instanceof ApiResponse<?> result
                    && result.getCode() >= 400 && result.getCode() < 600) {
                // ApiResponse 沿用 HTTP 码语义。只记业务码，避免把响应正文复制到错误字段。
                apiLog.setStatus(1);
                apiLog.setErrorMsg("ApiResponse code=" + result.getCode());
            }

            Long startedAt = START_TIME.get();
            long startTime = startedAt != null ? startedAt : System.currentTimeMillis();
            long endTime = System.currentTimeMillis();
            apiLog.setStartTime(startTime);
            apiLog.setEndTime(endTime);
            apiLog.setCostTime(endTime - startTime);

            // key=value 结构，便于 grep 与日志采集器解析；traceId 由日志 pattern 从 MDC 输出
            String operator = apiLog.getOperator() == null ? "-" : apiLog.getOperator().toString();
            String params = webLog.isSaveRequestData() ? orDash(apiLog.getRequest()) : "-";
            String response = webLog.isSaveResponseData() ? orDash(apiLog.getResponse()) : "-";

            if (apiLog.getStatus() == 0) {
                log.info("[WebLog] method={} path={} cost={}ms title={} type={} operator={} params={} response={}",
                        apiLog.getHttpMethod(), apiLog.getUrl(), apiLog.getCostTime(),
                        apiLog.getTitle(), apiLog.getBusinessType(), operator, params, response);
            } else {
                log.atLevel(e == null ? Level.WARN : Level.ERROR)
                        .log("[WebLog] method={} path={} cost={}ms title={} type={} operator={} params={} error={}",
                        apiLog.getHttpMethod(), apiLog.getUrl(), apiLog.getCostTime(),
                        apiLog.getTitle(), apiLog.getBusinessType(), operator, params,
                        orDash(apiLog.getErrorMsg()));
            }

            // 发布事件，由日志数据访问模块异步落库
            eventPublisher.publishEvent(new WebLogEvent(apiLog));

        } catch (Exception ex) {
            log.error("操作日志记录异常：", ex);
        } finally {
            START_TIME.remove();
        }
    }

    private String formatParams(JoinPoint joinPoint, String[] excludeParamNames) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String[] paramNames = signature.getParameterNames();
        Object[] args = joinPoint.getArgs();

        if (paramNames == null || args == null || paramNames.length == 0) {
            return "{}";
        }

        Set<String> excludeSet = excludeParamNames != null && excludeParamNames.length > 0
                ? Set.of(excludeParamNames) : Set.of();

        Map<String, Object> paramMap = new LinkedHashMap<>();
        for (int i = 0; i < paramNames.length; i++) {
            String paramName = paramNames[i];
            if (excludeSet.contains(paramName) || EXCLUDE_PROPERTIES.contains(paramName)) {
                paramMap.put(paramName, "******");
            } else {
                paramMap.put(paramName, maskSensitiveFields(args[i]));
            }
        }
        return toJson(paramMap);
    }

    /**
     * 序列化为 JSON 字符串。
     *
     * <p>失败时降级为 toString，避免日志切面因为某个参数无法序列化而丢掉整条日志记录。
     */
    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            log.warn("[WebLog] 序列化失败，降级为 toString: {}", e.getMessage());
            return String.valueOf(value);
        }
    }

    /**
     * 获取当前请求，非 Web 线程返回 {@code null}
     */
    private static HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        return attributes instanceof ServletRequestAttributes servletAttributes
                ? servletAttributes.getRequest() : null;
    }

    /**
     * 优先复用请求头 {@code X-Trace-Id}，缺省时生成一个
     */
    private static String resolveTraceId(HttpServletRequest request) {
        String traceId = request != null ? request.getHeader(TRACE_ID_HEADER) : null;
        return traceId == null || traceId.isBlank() ? UUID.fastUUID().toString(true) : traceId;
    }

    /**
     * 超长内容截断并补充省略号，避免日志里出现"看起来完整、实际已被切断"的 JSON
     */
    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength) + "...";
    }

    private static String orDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    private Object maskSensitiveFields(Object obj) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((k, v) -> {
                String key = String.valueOf(k);
                if (isSensitiveKey(key)) {
                    result.put(key, "******");
                } else {
                    result.put(key, maskSensitiveFields(v));
                }
            });
            return result;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = objectMapper.convertValue(obj, Map.class);
            return maskSensitiveFields(map);
        } catch (IllegalArgumentException ignored) {
            return obj;
        }
    }

    private String maskSensitiveJson(String json) {
        if (json == null || json.isBlank()) {
            return json;
        }
        try {
            Object parsed = objectMapper.readValue(json, Object.class);
            Object masked = maskSensitiveFields(parsed);
            return objectMapper.writeValueAsString(masked);
        } catch (Exception ignored) {
            return json;
        }
    }

    private static boolean isSensitiveKey(String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        return EXCLUDE_PROPERTIES.contains(key);
    }

}
