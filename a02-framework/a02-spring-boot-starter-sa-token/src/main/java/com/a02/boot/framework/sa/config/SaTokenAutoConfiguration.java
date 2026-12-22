package com.a02.boot.framework.sa.config;

import com.a02.boot.framework.sa.exception.SaTokenExceptionHandler;
import com.a02.boot.framework.sa.provider.DefaultStpLogicProvider;
import com.a02.boot.framework.sa.provider.StpLogicProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;

/**
 * Sa-Token 扩展自动配置。
 */
@AutoConfiguration
public class SaTokenAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(StpLogicProvider.class)
    public StpLogicProvider stpLogicProvider() {
        return new DefaultStpLogicProvider();
    }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(name = "org.springframework.web.bind.annotation.RestControllerAdvice")
    @ConditionalOnMissingBean(SaTokenExceptionHandler.class)
    public SaTokenExceptionHandler saTokenExceptionHandler() {
        return new SaTokenExceptionHandler();
    }

}
