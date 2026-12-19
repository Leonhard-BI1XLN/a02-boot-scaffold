package com.a02.boot.framework.protection.support;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.SimpleEvaluationContext;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 保护组件只读 SpEL 解析器。
 * <ul>
 *   <li>使用 {@link SimpleEvaluationContext#forReadOnlyDataBinding()} 禁止类型查找（{@code T(...)}）、构造器与任意方法调用；</li>
 *   <li>缓存已解析的 {@link Expression}，避免每次请求重复词法/语法解析；</li>
 *   <li>支持参数名（{@code #req.openid}）、索引变量（{@code #p0}/{@code #a0}）、{@code #methodName} 与 {@code #args}。</li>
 * </ul>
 */
public final class ProtectionSpelEvaluator {

    private final ExpressionParser parser = new SpelExpressionParser();
    private final ParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();
    private final Map<String, Expression> expressionCache = new ConcurrentHashMap<>();

    /**
     * 解析 SpEL 表达式并转为去首尾空白的字符串；结果为 {@code null} 或空白时返回 {@code null}。
     */
    public String evaluateToString(JoinPoint joinPoint, String spel) {
        if (!StringUtils.hasText(spel)) {
            return null;
        }
        Method method = resolveSpecificMethod(joinPoint);
        Object[] args = joinPoint.getArgs();

        SimpleEvaluationContext context = SimpleEvaluationContext.forReadOnlyDataBinding().build();
        context.setVariable("methodName", method.getName());
        context.setVariable("args", args);

        String[] parameterNames = resolveParameterNames(joinPoint, method);
        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                context.setVariable("p" + i, args[i]);
                context.setVariable("a" + i, args[i]);
                if (parameterNames != null && i < parameterNames.length && StringUtils.hasText(parameterNames[i])) {
                    context.setVariable(parameterNames[i], args[i]);
                }
            }
        }

        Expression expression = expressionCache.computeIfAbsent(spel, parser::parseExpression);
        Object value = expression.getValue(context);
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    public static Method resolveSpecificMethod(JoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        Object target = joinPoint.getTarget();
        return target != null ? AopUtils.getMostSpecificMethod(method, target.getClass()) : method;
    }

    private String[] resolveParameterNames(JoinPoint joinPoint, Method specificMethod) {
        String[] names = parameterNameDiscoverer.getParameterNames(specificMethod);
        if (names != null && names.length > 0) {
            return names;
        }
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        return signature.getParameterNames();
    }
}
