package com.a02.boot.framework.protection.support;

/**
 * 保护组件（限流 / 幂等）的当前用户标识解析器。
 * <p>
 * 默认接入 Sa-Token，并在非 Web 上下文（如异步任务、定时任务、消息消费者、单元测试）下安全降级返回 {@code null}；
 * 应用可通过自定义该 Bean 接入其他认证体系。
 * </p>
 */
@FunctionalInterface
public interface ProtectionUserResolver {

    /**
     * 解析当前登录用户标识，未登录或无上下文时返回 {@code null}。
     */
    String resolveUserId();
}
