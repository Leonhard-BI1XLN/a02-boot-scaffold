package com.a02.boot.framework.protection.config;

import com.a02.boot.framework.protection.support.ProtectionUserResolver;
import com.a02.boot.framework.protection.support.SaTokenProtectionUserResolver;
import com.a02.boot.framework.sa.provider.StpLogicProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 保护组件公共支撑自动配置（用户解析等）。
 */
@AutoConfiguration(afterName = "com.a02.boot.framework.sa.config.SaTokenAutoConfiguration")
public class ProtectionSupportAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(StpLogicProvider.class)
    static class SaTokenProviderUserResolverConfiguration {

        @Bean
        @ConditionalOnMissingBean(ProtectionUserResolver.class)
        public ProtectionUserResolver saTokenProviderProtectionUserResolver(
                ObjectProvider<StpLogicProvider> stpLogicProvider) {
            return new SaTokenProtectionUserResolver(() -> {
                StpLogicProvider provider = stpLogicProvider.getIfAvailable();
                return provider != null ? provider.getStpLogic() : cn.dev33.satoken.stp.StpUtil.stpLogic;
            });
        }
    }

    @Bean
    @ConditionalOnMissingClass("com.a02.boot.framework.sa.provider.StpLogicProvider")
    @ConditionalOnMissingBean(ProtectionUserResolver.class)
    public ProtectionUserResolver defaultProtectionUserResolver() {
        return new SaTokenProtectionUserResolver();
    }
}
