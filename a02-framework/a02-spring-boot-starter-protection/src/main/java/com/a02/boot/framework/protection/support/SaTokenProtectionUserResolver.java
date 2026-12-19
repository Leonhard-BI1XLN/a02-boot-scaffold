package com.a02.boot.framework.protection.support;

import cn.dev33.satoken.exception.SaTokenContextException;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import lombok.extern.slf4j.Slf4j;

import java.util.function.Supplier;

/**
 * 基于 Sa-Token 的默认用户标识解析器。
 * <p>
 * 支持按应用自定义的 {@link StpLogic}（例如 {@code StpKit.ADMIN} / {@code StpKit.USER}）解析当前用户，
 * 并在脱离 Web 上下文时吞掉 {@link SaTokenContextException} 安全返回 {@code null}。
 * </p>
 */
@Slf4j
public class SaTokenProtectionUserResolver implements ProtectionUserResolver {

    private final Supplier<StpLogic> stpLogicSupplier;

    public SaTokenProtectionUserResolver() {
        this(() -> StpUtil.stpLogic);
    }

    public SaTokenProtectionUserResolver(Supplier<StpLogic> stpLogicSupplier) {
        this.stpLogicSupplier = stpLogicSupplier != null ? stpLogicSupplier : () -> StpUtil.stpLogic;
    }

    @Override
    public String resolveUserId() {
        try {
            StpLogic stpLogic = stpLogicSupplier.get();
            if (stpLogic == null || !stpLogic.isLogin()) {
                return null;
            }
            Object loginId = stpLogic.getLoginId();
            return loginId != null ? String.valueOf(loginId) : null;
        } catch (SaTokenContextException ex) {
            log.debug("[保护组件] 当前线程无 Sa-Token 上下文，按匿名请求处理");
            return null;
        } catch (RuntimeException ex) {
            log.debug("[保护组件] 解析 Sa-Token 登录态失败，按匿名请求处理: {}", ex.getMessage());
            return null;
        }
    }
}
