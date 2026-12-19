package com.a02.boot.framework.protection.idempotent;

import com.a02.boot.framework.common.enums.ResponseEnum;
import com.a02.boot.framework.core.exception.BizException;
import com.a02.boot.framework.protection.support.ProtectionSpelEvaluator;
import com.a02.boot.framework.protection.support.ProtectionUserResolver;
import com.a02.boot.framework.protection.support.SaTokenProtectionUserResolver;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.ui.Model;
import org.springframework.ui.ModelMap;
import org.springframework.util.DigestUtils;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindingResult;
import org.springframework.validation.Errors;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 默认幂等 Key 解析器。
 * <ul>
 *   <li>{@link KeyStrategy#PARAM} / {@link KeyStrategy#USER_PARAM} 自动过滤 Servlet/流/BindingResult 等框架对象，
 *       避免序列化异常退化为数组对象引用哈希导致幂等失效；</li>
 *   <li>{@link KeyStrategy#EXPRESSION} 使用只读 {@link ProtectionSpelEvaluator} 并缓存表达式，空值/异常均 fail-closed。</li>
 * </ul>
 */
public class DefaultIdempotentKeyResolver implements IdempotentKeyResolver {

    private final ObjectMapper objectMapper;
    private final ProtectionUserResolver userResolver;
    private final ProtectionSpelEvaluator spelEvaluator = new ProtectionSpelEvaluator();

    public DefaultIdempotentKeyResolver(ObjectMapper objectMapper) {
        this(objectMapper, new SaTokenProtectionUserResolver());
    }

    public DefaultIdempotentKeyResolver(ObjectMapper objectMapper, ProtectionUserResolver userResolver) {
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.userResolver = userResolver != null ? userResolver : new SaTokenProtectionUserResolver();
    }

    @Override
    public String resolve(JoinPoint joinPoint, Idempotent idempotent) {
        return switch (idempotent.keyStrategy()) {
            case PARAM -> resolveByParam(joinPoint, idempotent);
            case USER_PARAM -> resolveByUserParam(joinPoint, idempotent);
            case USER_URL -> resolveByUserUrl(idempotent);
            case TOKEN -> resolveByToken(idempotent);
            case EXPRESSION -> resolveByExpression(joinPoint, idempotent);
        };
    }

    private String resolveByParam(JoinPoint joinPoint, Idempotent idempotent) {
        String methodKey = getMethodKey(joinPoint);
        String paramHash = getParamHash(joinPoint.getArgs());
        return buildKey(idempotent.prefix(), methodKey, paramHash);
    }

    private String resolveByUserParam(JoinPoint joinPoint, Idempotent idempotent) {
        String userId = getUserId();
        String methodKey = getMethodKey(joinPoint);
        String paramHash = getParamHash(joinPoint.getArgs());
        return buildKey(idempotent.prefix(), userId, methodKey, paramHash);
    }

    private String resolveByUserUrl(Idempotent idempotent) {
        String userId = getUserId();
        String requestUri = getRequestUri();
        return buildKey(idempotent.prefix(), userId, requestUri);
    }

    private String resolveByToken(Idempotent idempotent) {
        HttpServletRequest request = getRequest();
        String token = request.getHeader("X-Idempotent-Token");
        if (!StringUtils.hasText(token)) {
            token = request.getParameter("idempotentToken");
        }
        if (!StringUtils.hasText(token)) {
            throw new BizException(ResponseEnum.BAD_REQUEST.getCode(), "缺少幂等 Token");
        }
        return buildKey(idempotent.prefix(), token.trim());
    }

    private String resolveByExpression(JoinPoint joinPoint, Idempotent idempotent) {
        if (!StringUtils.hasText(idempotent.expression())) {
            throw new BizException(ResponseEnum.BAD_REQUEST.getCode(), "SpEL 表达式不能为空");
        }
        String key;
        try {
            key = spelEvaluator.evaluateToString(joinPoint, idempotent.expression());
        } catch (RuntimeException ex) {
            throw new BizException("幂等 SpEL 表达式解析失败", ex);
        }
        if (!StringUtils.hasText(key)) {
            throw new BizException(ResponseEnum.BAD_REQUEST.getCode(), "幂等 SpEL 表达式解析结果不能为空");
        }
        return buildKey(idempotent.prefix(), key);
    }

    private String getMethodKey(JoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        return signature.getDeclaringTypeName() + "#" + signature.getName();
    }

    private String getParamHash(Object[] args) {
        if (args == null || args.length == 0) {
            return "empty";
        }
        List<Object> normalized = normalizeArgsForHash(args);
        if (normalized.isEmpty()) {
            return "empty";
        }
        try {
            String json = objectMapper.writeValueAsString(normalized);
            return DigestUtils.md5DigestAsHex(json.getBytes(StandardCharsets.UTF_8));
        } catch (JsonProcessingException e) {
            return DigestUtils.md5DigestAsHex(
                    String.valueOf(Arrays.deepHashCode(normalized.toArray())).getBytes(StandardCharsets.UTF_8));
        }
    }

    private List<Object> normalizeArgsForHash(Object[] args) {
        List<Object> result = new ArrayList<>(args.length);
        for (Object arg : args) {
            if (isNonBusinessFrameworkArg(arg)) {
                continue;
            }
            if (arg instanceof MultipartFile file) {
                result.add(describeMultipartFile(file));
            } else if (arg instanceof MultipartFile[] files) {
                List<Map<String, Object>> described = new ArrayList<>(files.length);
                for (MultipartFile file : files) {
                    described.add(file != null ? describeMultipartFile(file) : null);
                }
                result.add(described);
            } else {
                result.add(arg);
            }
        }
        return result;
    }

    private Map<String, Object> describeMultipartFile(MultipartFile file) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("name", file.getName());
        meta.put("originalFilename", file.getOriginalFilename());
        meta.put("contentType", file.getContentType());
        meta.put("size", file.getSize());
        return meta;
    }

    private static boolean isNonBusinessFrameworkArg(Object arg) {
        return arg instanceof ServletRequest
                || arg instanceof ServletResponse
                || arg instanceof HttpSession
                || arg instanceof Principal
                || arg instanceof Locale
                || arg instanceof BindingResult
                || arg instanceof Errors
                || arg instanceof Model
                || arg instanceof ModelMap
                || arg instanceof InputStream
                || arg instanceof OutputStream
                || arg instanceof Reader
                || arg instanceof Writer;
    }

    private String getUserId() {
        String userId = userResolver.resolveUserId();
        return StringUtils.hasText(userId) ? userId : "anonymous";
    }

    private String getRequestUri() {
        return getRequest().getRequestURI();
    }

    private HttpServletRequest getRequest() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            throw new BizException(ResponseEnum.BAD_REQUEST.getCode(), "无法获取当前请求");
        }
        return attributes.getRequest();
    }

    private String buildKey(String... parts) {
        return String.join(":", parts);
    }
}
