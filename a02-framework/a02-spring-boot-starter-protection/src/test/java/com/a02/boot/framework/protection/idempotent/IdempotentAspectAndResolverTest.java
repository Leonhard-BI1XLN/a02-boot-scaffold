package com.a02.boot.framework.protection.idempotent;

import com.a02.boot.framework.common.enums.ResponseEnum;
import com.a02.boot.framework.core.exception.BizException;
import com.a02.boot.framework.protection.support.SaTokenProtectionUserResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link IdempotentAspect} 与 {@link DefaultIdempotentKeyResolver} 回归测试。
 */
class IdempotentAspectAndResolverTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @SuppressWarnings("unchecked")
    void releasesLockWithOwnerTokenViaLuaOnExceptionAndPreservesOriginalException() throws Throwable {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        // 即使 Redis 解锁阶段抛错，也不得掩盖原始业务异常
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new RuntimeException("redis unavailable"));

        DefaultIdempotentKeyResolver resolver = new DefaultIdempotentKeyResolver(objectMapper, () -> "u-88");
        IdempotentAspect aspect = new IdempotentAspect(redisTemplate, resolver, objectMapper, () -> "u-88");

        OrderServiceImpl target = new OrderServiceImpl();
        Method method = OrderServiceImpl.class.getMethod("createOrder", OrderRequest.class);
        ProceedingJoinPoint pjp = mockProceedingJoinPoint(target, method, new String[]{"req"}, new Object[]{new OrderRequest("ORD-1", 100)});
        IllegalStateException businessFailure = new IllegalStateException("downstream failed");
        when(pjp.proceed()).thenThrow(businessFailure);

        assertThatThrownBy(() -> aspect.around(pjp)).isSameAs(businessFailure);

        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> tokenCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOps).setIfAbsent(keyCaptor.capture(), tokenCaptor.capture(), eq(5L), eq(TimeUnit.SECONDS));
        assertThat(tokenCaptor.getValue()).isNotBlank().isNotEqualTo("1");

        // 必须通过原子 Lua 脚本比对同一个 token 释放，禁止无条件 redisTemplate.delete(key)
        verify(redisTemplate, never()).delete(anyString());
        verify(redisTemplate).execute(
                eq(IdempotentAspect.UNLOCK_SCRIPT),
                eq(List.of(keyCaptor.getValue())),
                eq(tokenCaptor.getValue())
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void duplicateSubmissionThrowsConflictWithCustomAnnotationMessage() throws Exception {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class))).thenReturn(false);

        DefaultIdempotentKeyResolver resolver = new DefaultIdempotentKeyResolver(objectMapper, () -> "u-1");
        IdempotentAspect aspect = new IdempotentAspect(redisTemplate, resolver, objectMapper, () -> "u-1");

        OrderServiceImpl target = new OrderServiceImpl();
        Method method = OrderServiceImpl.class.getMethod("createOrder", OrderRequest.class);
        ProceedingJoinPoint pjp = mockProceedingJoinPoint(target, method, new String[]{"req"}, new Object[]{new OrderRequest("ORD-2", 200)});

        assertThatThrownBy(() -> aspect.around(pjp))
                .isInstanceOf(BizException.class)
                .satisfies(ex -> {
                    BizException biz = (BizException) ex;
                    assertThat(biz.getCode()).isEqualTo(ResponseEnum.CONFLICT.getCode());
                    assertThat(biz.getMessage()).isEqualTo("订单已提交，请勿重复操作");
                });
    }

    @Test
    void paramStrategyRemainsDeterministicWithServletAndMultipartArguments() throws Exception {
        DefaultIdempotentKeyResolver resolver = new DefaultIdempotentKeyResolver(
                objectMapper, new SaTokenProtectionUserResolver());

        OrderServiceImpl target = new OrderServiceImpl();
        Method method = OrderServiceImpl.class.getMethod(
                "uploadWithServletArgs", OrderRequest.class, HttpServletRequest.class,
                HttpServletResponse.class, BindingResult.class, MultipartFile.class);
        Idempotent annotation = method.getAnnotation(Idempotent.class);

        OrderRequest dto1 = new OrderRequest("ORD-99", 500);
        OrderRequest dto2 = new OrderRequest("ORD-99", 500);
        MockMultipartFile file1 = new MockMultipartFile("file", "a.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile file2 = new MockMultipartFile("file", "a.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile fileDiff = new MockMultipartFile("file", "b.txt", "text/plain", "world!".getBytes(StandardCharsets.UTF_8));

        JoinPoint jp1 = mockJoinPoint(target, method, new String[]{"req", "request", "response", "bindingResult", "file"},
                new Object[]{dto1, new MockHttpServletRequest(), new MockHttpServletResponse(),
                        new BeanPropertyBindingResult(dto1, "req"), file1});
        JoinPoint jp2 = mockJoinPoint(target, method, new String[]{"req", "request", "response", "bindingResult", "file"},
                new Object[]{dto2, new MockHttpServletRequest(), new MockHttpServletResponse(),
                        new BeanPropertyBindingResult(dto2, "req"), file2});
        JoinPoint jpDiff = mockJoinPoint(target, method, new String[]{"req", "request", "response", "bindingResult", "file"},
                new Object[]{dto2, new MockHttpServletRequest(), new MockHttpServletResponse(),
                        new BeanPropertyBindingResult(dto2, "req"), fileDiff});

        String key1 = resolver.resolve(jp1, annotation);
        String key2 = resolver.resolve(jp2, annotation);
        String keyDiff = resolver.resolve(jpDiff, annotation);

        assertThat(key1).isEqualTo(key2);
        assertThat(key1).isNotEqualTo(keyDiff);
        assertThat(key1).contains(":anonymous:");
    }

    @Test
    void expressionStrategyEvaluatesSafelyAndRejectsNullOrUnsafeSpel() throws Exception {
        DefaultIdempotentKeyResolver resolver = new DefaultIdempotentKeyResolver(objectMapper, () -> "u-1");
        OrderServiceImpl target = new OrderServiceImpl();

        Method exprMethod = OrderServiceImpl.class.getMethod("byExpression", OrderRequest.class);
        Idempotent exprAnn = exprMethod.getAnnotation(Idempotent.class);

        String resolved = resolver.resolve(
                mockJoinPoint(target, exprMethod, new String[]{"req"}, new Object[]{new OrderRequest("ORD-77", 10)}),
                exprAnn
        );
        assertThat(resolved).isEqualTo("idempotent:ORD-77");

        // null / 空白求值不得退化为 "idempotent:null"
        assertThatThrownBy(() -> resolver.resolve(
                mockJoinPoint(target, exprMethod, new String[]{"req"}, new Object[]{new OrderRequest("   ", 10)}),
                exprAnn
        )).isInstanceOf(BizException.class);

        // 阻断 T(java.lang.Runtime) 等危险 SpEL 类型调用
        Method unsafeMethod = OrderServiceImpl.class.getMethod("byUnsafeExpression");
        Idempotent unsafeAnn = unsafeMethod.getAnnotation(Idempotent.class);
        assertThatThrownBy(() -> resolver.resolve(
                mockJoinPoint(target, unsafeMethod, new String[0], new Object[0]),
                unsafeAnn
        )).isInstanceOf(BizException.class);
    }

    @Test
    void tokenStrategyTrimsHeaderAndRejectsMissingToken() throws Exception {
        DefaultIdempotentKeyResolver resolver = new DefaultIdempotentKeyResolver(objectMapper, () -> "u-1");
        OrderServiceImpl target = new OrderServiceImpl();
        Method method = OrderServiceImpl.class.getMethod("byToken");
        Idempotent annotation = method.getAnnotation(Idempotent.class);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Idempotent-Token", "  tok-123  ");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        assertThat(resolver.resolve(mockJoinPoint(target, method, new String[0], new Object[0]), annotation))
                .isEqualTo("idempotent:tok-123");

        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        assertThatThrownBy(() -> resolver.resolve(mockJoinPoint(target, method, new String[0], new Object[0]), annotation))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getCode())
                .isEqualTo(ResponseEnum.BAD_REQUEST.getCode());
    }

    @Test
    void logFormatterRedactsSensitiveFieldsAndSkipsServletObjects() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        DefaultIdempotentKeyResolver resolver = new DefaultIdempotentKeyResolver(objectMapper, () -> "u-1");
        IdempotentAspect aspect = new IdempotentAspect(redisTemplate, resolver, objectMapper, () -> "u-1");

        String formatted = aspect.formatParamsForLog(
                new String[]{"password", "payload", "request"},
                new Object[]{"s3cr3t!", Map.of("orderNo", "ORD-1", "accessToken", "tok-999"), new MockHttpServletRequest()}
        );
        assertThat(formatted).doesNotContain("s3cr3t!").doesNotContain("tok-999");
        assertThat(formatted).contains("\"password\":\"***\"").contains("\"accessToken\":\"***\"").contains("ORD-1");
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

    private ProceedingJoinPoint mockProceedingJoinPoint(Object target, Method method, String[] paramNames, Object[] args) {
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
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

    public record OrderRequest(String orderNo, int amount) {
    }

    static class OrderServiceImpl {

        @Idempotent(keyStrategy = KeyStrategy.PARAM, timeout = 5, message = "订单已提交，请勿重复操作")
        public String createOrder(OrderRequest req) {
            return "ok";
        }

        @Idempotent(keyStrategy = KeyStrategy.USER_PARAM, timeout = 10)
        public void uploadWithServletArgs(OrderRequest req,
                                          HttpServletRequest request,
                                          HttpServletResponse response,
                                          BindingResult bindingResult,
                                          MultipartFile file) {
        }

        @Idempotent(keyStrategy = KeyStrategy.EXPRESSION, expression = "#req.orderNo")
        public void byExpression(OrderRequest req) {
        }

        @Idempotent(keyStrategy = KeyStrategy.EXPRESSION, expression = "T(java.lang.Runtime).getRuntime().toString()")
        public void byUnsafeExpression() {
        }

        @Idempotent(keyStrategy = KeyStrategy.TOKEN)
        public void byToken() {
        }
    }
}
