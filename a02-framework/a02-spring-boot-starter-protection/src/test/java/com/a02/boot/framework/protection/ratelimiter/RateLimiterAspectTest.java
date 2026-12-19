package com.a02.boot.framework.protection.ratelimiter;

import com.a02.boot.framework.common.enums.ResponseEnum;
import com.a02.boot.framework.core.exception.BizException;
import com.a02.boot.framework.protection.support.SaTokenProtectionUserResolver;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.web.context.request.RequestContextHolder;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RateLimiterAspect} 并发原子性、多窗口防碰撞、SpEL 安全与代理兼容性测试。
 */
class RateLimiterAspectTest {

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void usesAtomicLuaScriptAndRespectsCustomAnnotationMessage() throws Exception {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any()))
                .thenReturn(1L)
                .thenReturn(0L);

        Clock fixedClock = Clock.fixed(Instant.ofEpochMilli(1_700_000_005_123L), ZoneOffset.UTC);
        RateLimiterAspect aspect = new RateLimiterAspect(redisTemplate, () -> "u-101", fixedClock);

        DemoServiceImpl target = new DemoServiceImpl();
        Method method = DemoServiceImpl.class.getMethod("customMessageEndpoint");
        JoinPoint joinPoint = mockJoinPoint(target, method, new String[0], new Object[0]);

        aspect.doBefore(joinPoint);

        assertThatThrownBy(() -> aspect.doBefore(joinPoint))
                .isInstanceOf(BizException.class)
                .satisfies(ex -> {
                    BizException biz = (BizException) ex;
                    assertThat(biz.getCode()).isEqualTo(ResponseEnum.TO_MANY_REQUESTS.getCode());
                    assertThat(biz.getMessage()).isEqualTo("触发自定义限流提示");
                });
    }

    @Test
    @SuppressWarnings("unchecked")
    void stackedRateLimitersDoNotCollideAtSharedEpochBoundary() throws Exception {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any())).thenReturn(1L);

        // 整点时间戳 3_600_000ms：10s 窗口与 3600s 窗口的 windowStart 均为 3_600_000
        Clock hourBoundaryClock = Clock.fixed(Instant.ofEpochMilli(3_600_000L), ZoneOffset.UTC);
        RateLimiterAspect aspect = new RateLimiterAspect(redisTemplate, () -> "u-1", hourBoundaryClock);

        DemoServiceImpl target = new DemoServiceImpl();
        Method method = DemoServiceImpl.class.getMethod("stackedWindows");
        JoinPoint joinPoint = mockJoinPoint(target, method, new String[0], new Object[0]);

        aspect.doBefore(joinPoint);

        ArgumentCaptor<List<String>> keysCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<Object> limitCaptor = ArgumentCaptor.forClass(Object.class);
        ArgumentCaptor<Object> ttlCaptor = ArgumentCaptor.forClass(Object.class);
        verify(redisTemplate, times(2)).execute(
                any(RedisScript.class),
                keysCaptor.capture(),
                limitCaptor.capture(),
                ttlCaptor.capture()
        );

        List<List<String>> allKeys = keysCaptor.getAllValues();
        String keyShort = allKeys.get(0).get(0);
        String keyLong = allKeys.get(1).get(0);
        assertThat(keyShort).isNotEqualTo(keyLong);
        assertThat(keyShort).endsWith(":r0:10000:3600000");
        assertThat(keyLong).endsWith(":r1:3600000:3600000");
        assertThat(limitCaptor.getAllValues()).containsExactly("5", "100");
        assertThat(ttlCaptor.getAllValues()).containsExactly("10000", "3600000");
    }

    @Test
    void rejectsNonPositiveOrSubMillisecondWindowWithoutDivideByZero() throws Exception {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        RateLimiterAspect aspect = new RateLimiterAspect(redisTemplate, () -> null);

        DemoServiceImpl target = new DemoServiceImpl();
        Method zeroTime = DemoServiceImpl.class.getMethod("invalidZeroTime");
        Method subMillis = DemoServiceImpl.class.getMethod("invalidSubMillis");

        assertThatThrownBy(() -> aspect.doBefore(mockJoinPoint(target, zeroTime, new String[0], new Object[0])))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> aspect.doBefore(mockJoinPoint(target, subMillis, new String[0], new Object[0])))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void evaluatesReadOnlySpelAndBlocksUnsafeTypeInvocationAndBlankKey() throws Exception {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any())).thenReturn(1L);
        RateLimiterAspect aspect = new RateLimiterAspect(redisTemplate, () -> null);

        DemoServiceImpl target = new DemoServiceImpl();
        Method customOk = DemoServiceImpl.class.getMethod("customSpelEndpoint", RequestPayload.class);
        JoinPoint okJp = mockJoinPoint(
                target,
                customOk,
                new String[]{"req"},
                new Object[]{new RequestPayload("wx", "openid-123")}
        );
        aspect.doBefore(okJp);

        ArgumentCaptor<List<String>> keysCaptor = ArgumentCaptor.forClass(List.class);
        verify(redisTemplate).execute(any(RedisScript.class), keysCaptor.capture(), any(), any());
        assertThat(keysCaptor.getValue().get(0)).contains(":custom:wx:openid-123:");

        // 空白结果应 fail-closed，拒绝退化为全局限流桶
        JoinPoint blankJp = mockJoinPoint(
                target,
                customOk,
                new String[]{"req"},
                new Object[]{new RequestPayload("   ", "   ")}
        );
        Method blankOnly = DemoServiceImpl.class.getMethod("customBlankSpelEndpoint", RequestPayload.class);
        assertThatThrownBy(() -> aspect.doBefore(mockJoinPoint(
                target, blankOnly, new String[]{"req"}, new Object[]{new RequestPayload("wx", "   ")})))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getCode())
                .isEqualTo(ResponseEnum.BAD_REQUEST.getCode());

        // SimpleEvaluationContext 应阻断 T(java.lang.System) 类型调用
        Method unsafeSpel = DemoServiceImpl.class.getMethod("unsafeSpelEndpoint");
        assertThatThrownBy(() -> aspect.doBefore(mockJoinPoint(target, unsafeSpel, new String[0], new Object[0])))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getCode())
                .isEqualTo(ResponseEnum.INTERNAL_SERVER_ERROR.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void handlesNonWebSaTokenContextAndJdkProxyAnnotationsCleanly() throws Exception {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any())).thenReturn(1L);

        // 使用默认 SaTokenProtectionUserResolver 在无 Web 上下文下不应抛出 SaTokenContextException
        RateLimiterAspect aspect = new RateLimiterAspect(redisTemplate, new SaTokenProtectionUserResolver());

        DemoServiceImpl target = new DemoServiceImpl();
        // 模拟 JDK 动态代理：签名上是接口方法（无注解），实现类方法上带 @RateLimiter(USER)
        Method interfaceMethod = DemoService.class.getMethod("proxiedUserLimited");
        JoinPoint jp = mockJoinPoint(target, interfaceMethod, new String[0], new Object[0]);

        aspect.doBefore(jp);

        ArgumentCaptor<List<String>> keysCaptor = ArgumentCaptor.forClass(List.class);
        verify(redisTemplate).execute(any(RedisScript.class), keysCaptor.capture(), any(), any());
        assertThat(keysCaptor.getValue().get(0)).contains(":user:anonymous:");
    }

    private JoinPoint mockJoinPoint(Object target, Method method, String[] paramNames, Object[] args) {
        JoinPoint joinPoint = mock(JoinPoint.class);
        MethodSignature signature = mock(MethodSignature.class);
        when(joinPoint.getTarget()).thenReturn(target);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.getArgs()).thenReturn(args);
        when(signature.getMethod()).thenReturn(method);
        when(signature.getDeclaringTypeName()).thenReturn(method.getDeclaringClass().getName());
        when(signature.getName()).thenReturn(method.getName());
        when(signature.getParameterNames()).thenReturn(paramNames);
        return joinPoint;
    }

    public record RequestPayload(String channelCode, String openid) {
    }

    interface DemoService {
        void proxiedUserLimited();
    }

    static class DemoServiceImpl implements DemoService {

        @RateLimiter(count = 1, time = 10, message = "触发自定义限流提示")
        public void customMessageEndpoint() {
        }

        @RateLimiter(count = 5, time = 10, timeUnit = TimeUnit.SECONDS)
        @RateLimiter(count = 100, time = 3600, timeUnit = TimeUnit.SECONDS)
        public void stackedWindows() {
        }

        @RateLimiter(count = 5, time = 0)
        public void invalidZeroTime() {
        }

        @RateLimiter(count = 5, time = 500, timeUnit = TimeUnit.NANOSECONDS)
        public void invalidSubMillis() {
        }

        @RateLimiter(limitType = LimitType.CUSTOM, key = "#req.channelCode + ':' + #req.openid")
        public void customSpelEndpoint(RequestPayload req) {
        }

        @RateLimiter(limitType = LimitType.CUSTOM, key = "#req.openid")
        public void customBlankSpelEndpoint(RequestPayload req) {
        }

        @RateLimiter(limitType = LimitType.CUSTOM, key = "T(java.lang.System).getProperty('user.name')")
        public void unsafeSpelEndpoint() {
        }

        @Override
        @RateLimiter(limitType = LimitType.USER, count = 3, time = 60)
        public void proxiedUserLimited() {
        }
    }
}
