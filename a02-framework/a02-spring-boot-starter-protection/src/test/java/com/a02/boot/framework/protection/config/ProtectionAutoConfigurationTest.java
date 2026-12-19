package com.a02.boot.framework.protection.config;

import cn.dev33.satoken.stp.StpLogic;
import com.a02.boot.framework.protection.idempotent.IdempotentAspect;
import com.a02.boot.framework.protection.idempotent.IdempotentKeyResolver;
import com.a02.boot.framework.protection.ratelimiter.RateLimiterAspect;
import com.a02.boot.framework.protection.support.ProtectionUserResolver;
import com.a02.boot.framework.sa.provider.StpLogicProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 保护组件自动配置回归测试。
 */
class ProtectionAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ProtectionSupportAutoConfiguration.class,
                    IdempotentAutoConfiguration.class,
                    RateLimiterAutoConfiguration.class
            ));

    @Test
    void registersAspectsWithStandardStringRedisTemplateWithoutCustomRedisTemplateBean() {
        contextRunner
                .withBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class))
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(ProtectionUserResolver.class);
                    assertThat(context).hasSingleBean(IdempotentKeyResolver.class);
                    assertThat(context).hasSingleBean(IdempotentAspect.class);
                    assertThat(context).hasSingleBean(RateLimiterAspect.class);
                });
    }

    @Test
    void backsOffGracefullyWhenStringRedisTemplateIsAbsent() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(IdempotentAspect.class);
            assertThat(context).doesNotHaveBean(RateLimiterAspect.class);
            assertThat(context).hasSingleBean(IdempotentKeyResolver.class);
        });
    }

    @Test
    void respectsEnabledToggleProperties() {
        contextRunner
                .withBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class))
                .withPropertyValues(
                        "a02.protection.idempotent.enabled=false",
                        "a02.protection.rate-limiter.enabled=false"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(IdempotentAspect.class);
                    assertThat(context).doesNotHaveBean(IdempotentKeyResolver.class);
                    assertThat(context).doesNotHaveBean(RateLimiterAspect.class);
                });
    }

    @Test
    void wiresCustomStpLogicProviderIntoDefaultUserResolver() {
        StpLogic adminLogic = mock(StpLogic.class);
        when(adminLogic.isLogin()).thenReturn(true);
        when(adminLogic.getLoginId()).thenReturn(9527L);

        contextRunner
                .withBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class))
                .withBean(StpLogicProvider.class, () -> () -> adminLogic)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    ProtectionUserResolver resolver = context.getBean(ProtectionUserResolver.class);
                    assertThat(resolver.resolveUserId()).isEqualTo("9527");
                });
    }

    @Test
    void allowsApplicationToOverrideProtectionUserResolver() {
        ProtectionUserResolver custom = () -> "custom-user-42";
        contextRunner
                .withBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class))
                .withBean(ProtectionUserResolver.class, () -> custom)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(ProtectionUserResolver.class)).isSameAs(custom);
                });
    }
}
