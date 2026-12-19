package com.a02.boot.framework.protection.ratelimiter;

import com.a02.boot.framework.common.enums.ResponseEnum;
import com.a02.boot.framework.core.exception.BizException;
import com.a02.boot.framework.core.utils.IPUtils;
import com.a02.boot.framework.protection.support.ProtectionSpelEvaluator;
import com.a02.boot.framework.protection.support.ProtectionUserResolver;
import com.a02.boot.framework.protection.support.SaTokenProtectionUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.time.Clock;
import java.util.Collections;
import java.util.Objects;
import java.util.Set;

import static com.a02.boot.framework.common.enums.ResponseEnum.TO_MANY_REQUESTS;

/**
 * 限流切面（基于单 Key 原子 Lua 固定窗口计数，兼容 Redis 单机与 Cluster）。
 */
@Slf4j
@Aspect
public class RateLimiterAspect {

    /**
     * 原子固定窗口限流脚本：
     * <ul>
     *   <li>仅在当前计数小于阈值时执行 {@code INCR}，避免已被拦截的请求继续抬高计数；</li>
     *   <li>首次写入或异常残留无 TTL 键（{@code PTTL < 0}）时在同一原子脚本内设置 {@code PEXPIRE}，杜绝永久锁死；</li>
     *   <li>返回 {@code 1} 表示放行，{@code 0} 表示触发限流。</li>
     * </ul>
     */
    static final DefaultRedisScript<Long> RATE_LIMIT_SCRIPT = createRateLimitScript();

    private final StringRedisTemplate stringRedisTemplate;
    private final ProtectionUserResolver userResolver;
    private final Clock clock;
    private final ProtectionSpelEvaluator spelEvaluator = new ProtectionSpelEvaluator();

    public RateLimiterAspect(StringRedisTemplate stringRedisTemplate) {
        this(stringRedisTemplate, new SaTokenProtectionUserResolver(), Clock.systemUTC());
    }

    public RateLimiterAspect(StringRedisTemplate stringRedisTemplate, ProtectionUserResolver userResolver) {
        this(stringRedisTemplate, userResolver, Clock.systemUTC());
    }

    RateLimiterAspect(StringRedisTemplate stringRedisTemplate, ProtectionUserResolver userResolver, Clock clock) {
        this.stringRedisTemplate = Objects.requireNonNull(stringRedisTemplate, "stringRedisTemplate must not be null");
        this.userResolver = userResolver != null ? userResolver : new SaTokenProtectionUserResolver();
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    private static DefaultRedisScript<Long> createRateLimitScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setResultType(Long.class);
        script.setScriptText("""
                local current = tonumber(redis.call('GET', KEYS[1]) or '0')
                local limit = tonumber(ARGV[1])
                if current >= limit then
                    return 0
                end
                local nextVal = redis.call('INCR', KEYS[1])
                if nextVal == 1 or redis.call('PTTL', KEYS[1]) < 0 then
                    redis.call('PEXPIRE', KEYS[1], tonumber(ARGV[2]))
                end
                return 1
                """);
        return script;
    }

    @Before("@annotation(com.a02.boot.framework.protection.ratelimiter.RateLimiter) || @annotation(com.a02.boot.framework.protection.ratelimiter.RateLimiters)")
    public void doBefore(JoinPoint joinPoint) {
        Set<RateLimiter> rateLimiters = resolveRateLimiters(joinPoint);
        if (rateLimiters.isEmpty()) {
            return;
        }
        int ruleIndex = 0;
        for (RateLimiter rateLimiter : rateLimiters) {
            checkRateLimit(joinPoint, rateLimiter, ruleIndex++);
        }
    }

    private Set<RateLimiter> resolveRateLimiters(JoinPoint joinPoint) {
        Method specificMethod = ProtectionSpelEvaluator.resolveSpecificMethod(joinPoint);
        Set<RateLimiter> rateLimiters = AnnotatedElementUtils.findMergedRepeatableAnnotations(
                specificMethod, RateLimiter.class, RateLimiters.class);
        if (!rateLimiters.isEmpty()) {
            return rateLimiters;
        }
        Method signatureMethod = ((MethodSignature) joinPoint.getSignature()).getMethod();
        return AnnotatedElementUtils.findMergedRepeatableAnnotations(
                signatureMethod, RateLimiter.class, RateLimiters.class);
    }

    private void checkRateLimit(JoinPoint joinPoint, RateLimiter rateLimiter, int ruleIndex) {
        if (rateLimiter.count() <= 0) {
            throw new IllegalArgumentException("限流阈值 count 必须大于 0");
        }
        if (rateLimiter.time() <= 0) {
            throw new IllegalArgumentException("限流时间窗口 time 必须大于 0");
        }
        long windowMillis = rateLimiter.timeUnit().toMillis(rateLimiter.time());
        if (windowMillis <= 0) {
            throw new IllegalArgumentException("限流时间窗口换算为毫秒后必须大于 0");
        }

        String baseKey = buildKey(joinPoint, rateLimiter);
        long windowStart = (clock.millis() / windowMillis) * windowMillis;
        // 包含规则序号与窗口毫秒数，防止同方法叠加多条 @RateLimiter 规则在整点/公共窗口边界共享同一 Redis Key
        String windowKey = baseKey + ":r" + ruleIndex + ":" + windowMillis + ":" + windowStart;

        Long allowed = stringRedisTemplate.execute(
                RATE_LIMIT_SCRIPT,
                Collections.singletonList(windowKey),
                String.valueOf(rateLimiter.count()),
                String.valueOf(windowMillis)
        );

        if (!Long.valueOf(1L).equals(allowed)) {
            if (log.isWarnEnabled()) {
                logEvent(false, joinPoint, rateLimiter, baseKey);
            }
            String message = StringUtils.hasText(rateLimiter.message())
                    ? rateLimiter.message()
                    : TO_MANY_REQUESTS.getMessage();
            throw new BizException(TO_MANY_REQUESTS.getCode(), message);
        }

        if (log.isDebugEnabled()) {
            logEvent(true, joinPoint, rateLimiter, baseKey);
        }
    }

    private void logEvent(boolean allowed, JoinPoint joinPoint, RateLimiter rateLimiter, String baseKey) {
        HttpServletRequest request = getRequest();
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String method = signature.getDeclaringTypeName() + "." + signature.getName();
        String httpMethod = request != null ? request.getMethod() : "UNKNOWN";
        String uri = request != null ? request.getRequestURI() : "UNKNOWN";
        String ip = request != null ? IPUtils.getIpAddr(request) : "UNKNOWN";
        String userId = userResolver.resolveUserId();
        if (allowed) {
            log.debug("[限流通过] URI: {} {} | 方法: {} | 用户ID: {} | IP: {} | 限流Key: {} | 限流规则: {}次/{}{}",
                    httpMethod, uri, method, userId, ip, baseKey, rateLimiter.count(), rateLimiter.time(),
                    rateLimiter.timeUnit().name().toLowerCase());
        } else {
            log.warn("[限流拦截] 请求被限流 | URI: {} {} | 方法: {} | 用户ID: {} | IP: {} | 限流Key: {} | 限流规则: {}次/{}{} | 限流类型: {}",
                    httpMethod, uri, method, userId, ip, baseKey, rateLimiter.count(), rateLimiter.time(),
                    rateLimiter.timeUnit().name().toLowerCase(), rateLimiter.limitType());
        }
    }

    private String buildKey(JoinPoint joinPoint, RateLimiter rateLimiter) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String methodKey = signature.getDeclaringTypeName() + "#" + signature.getName();

        StringBuilder keyBuilder = new StringBuilder(rateLimiter.prefix())
                .append(":")
                .append(methodKey);

        switch (rateLimiter.limitType()) {
            case IP -> keyBuilder.append(":ip:").append(getClientIp());
            case USER -> keyBuilder.append(":user:").append(getUserIdOrAnonymous());
            case CUSTOM -> {
                String customKey;
                try {
                    customKey = spelEvaluator.evaluateToString(joinPoint, rateLimiter.key());
                } catch (RuntimeException ex) {
                    log.error("[限流错误] CUSTOM SpEL 表达式解析失败 | 方法: {} | SpEL: {} | 错误: {}",
                            methodKey, rateLimiter.key(), ex.getMessage(), ex);
                    throw new BizException(ResponseEnum.INTERNAL_SERVER_ERROR.getCode(), "限流规则配置异常");
                }
                if (!StringUtils.hasText(customKey)) {
                    log.warn("[限流错误] CUSTOM 限流 Key 解析为空，拒绝降级为全局桶 | 方法: {} | SpEL: {}",
                            methodKey, rateLimiter.key());
                    throw new BizException(ResponseEnum.BAD_REQUEST.getCode(), "限流标识不能为空");
                }
                keyBuilder.append(":custom:").append(customKey);
            }
            case DEFAULT -> keyBuilder.append(":default");
        }

        return keyBuilder.toString();
    }

    private HttpServletRequest getRequest() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes != null ? attributes.getRequest() : null;
    }

    private String getClientIp() {
        HttpServletRequest request = getRequest();
        if (request == null) {
            return "unknown";
        }
        return IPUtils.getIpAddr(request);
    }

    private String getUserIdOrAnonymous() {
        String userId = userResolver.resolveUserId();
        return StringUtils.hasText(userId) ? userId : "anonymous";
    }
}
