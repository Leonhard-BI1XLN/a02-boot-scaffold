package com.a02.boot.framework.protection.config;

import com.a02.boot.framework.protection.ratelimiter.RateLimiterAspect;
import com.a02.boot.framework.protection.support.ProtectionUserResolver;
import com.a02.boot.framework.protection.support.SaTokenProtectionUserResolver;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 限流自动配置
 */
@Slf4j
@AutoConfiguration(
        after = ProtectionSupportAutoConfiguration.class,
        afterName = "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration"
)
@ConditionalOnClass(StringRedisTemplate.class)
@ConditionalOnProperty(prefix = "a02.protection.rate-limiter", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RateLimiterAutoConfiguration {

    @Bean
    @ConditionalOnBean(StringRedisTemplate.class)
    @ConditionalOnMissingBean
    public RateLimiterAspect rateLimiterAspect(
            StringRedisTemplate stringRedisTemplate,
            ObjectProvider<ProtectionUserResolver> userResolverProvider) {
        ProtectionUserResolver userResolver = userResolverProvider.getIfAvailable(SaTokenProtectionUserResolver::new);
        log.info("启用限流功能，初始化 RateLimiterAspect");
        return new RateLimiterAspect(stringRedisTemplate, userResolver);
    }
}
