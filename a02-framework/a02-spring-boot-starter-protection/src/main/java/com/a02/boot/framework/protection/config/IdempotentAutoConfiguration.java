package com.a02.boot.framework.protection.config;

import com.a02.boot.framework.protection.idempotent.DefaultIdempotentKeyResolver;
import com.a02.boot.framework.protection.idempotent.IdempotentAspect;
import com.a02.boot.framework.protection.idempotent.IdempotentKeyResolver;
import com.a02.boot.framework.protection.support.ProtectionUserResolver;
import com.a02.boot.framework.protection.support.SaTokenProtectionUserResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 幂等性自动配置
 */
@AutoConfiguration(
        after = ProtectionSupportAutoConfiguration.class,
        afterName = {
                "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration",
                "org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration"
        }
)
@ConditionalOnClass(StringRedisTemplate.class)
@ConditionalOnProperty(prefix = "a02.protection.idempotent", name = "enabled", havingValue = "true", matchIfMissing = true)
public class IdempotentAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public IdempotentKeyResolver idempotentKeyResolver(
            ObjectProvider<ObjectMapper> objectMapperProvider,
            ObjectProvider<ProtectionUserResolver> userResolverProvider) {
        ObjectMapper objectMapper = objectMapperProvider.getIfAvailable(ObjectMapper::new);
        ProtectionUserResolver userResolver = userResolverProvider.getIfAvailable(SaTokenProtectionUserResolver::new);
        return new DefaultIdempotentKeyResolver(objectMapper, userResolver);
    }

    @Bean
    @ConditionalOnBean(StringRedisTemplate.class)
    @ConditionalOnMissingBean
    public IdempotentAspect idempotentAspect(
            StringRedisTemplate stringRedisTemplate,
            IdempotentKeyResolver keyResolver,
            ObjectProvider<ObjectMapper> objectMapperProvider,
            ObjectProvider<ProtectionUserResolver> userResolverProvider) {
        ObjectMapper objectMapper = objectMapperProvider.getIfAvailable(ObjectMapper::new);
        ProtectionUserResolver userResolver = userResolverProvider.getIfAvailable(SaTokenProtectionUserResolver::new);
        return new IdempotentAspect(stringRedisTemplate, keyResolver, objectMapper, userResolver);
    }
}
