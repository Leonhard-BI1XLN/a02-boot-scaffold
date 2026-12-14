package com.a02.boot.framework.mybatisplus.config;

import com.a02.boot.framework.mybatisplus.handler.InjectionMetaObjectHandler;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 自动配置类
 * <p>
 * 统一装配分页、乐观锁、防全表更新删除、审计字段自动填充与全局配置。
 * </p>
 * <p>
 * 同一个应用只能引入一套 ORM，否则会出现多个 SqlSessionFactory 冲突。
 * </p>
 */
@Configuration
public class MybatisPlusAutoConfiguration {

    /**
     * 组装 MyBatis-Plus 核心拦截器链。
     * <p>应用自行配置整条链时，可将 {@code a02.mybatis-plus.default-interceptor.enabled} 设为
     * {@code false}，并按需注册分页和乐观锁。此开关不影响审计字段填充。</p>
     *
     * @return MyBatis-Plus 拦截器
     */
    @Bean
    @ConditionalOnProperty(prefix = "a02.mybatis-plus.default-interceptor", name = "enabled",
            matchIfMissing = true)
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 分页插件
        interceptor.addInnerInterceptor(paginationInnerInterceptor());
        // 乐观锁插件
        interceptor.addInnerInterceptor(optimisticLockerInnerInterceptor());
        return interceptor;
    }


    /**
     * 分页插件，自动识别数据库类型
     */
    public PaginationInnerInterceptor paginationInnerInterceptor() {
        PaginationInnerInterceptor paginationInnerInterceptor = new PaginationInnerInterceptor();
        // 分页合理化
        paginationInnerInterceptor.setOverflow(true);
        return paginationInnerInterceptor;
    }

    /**
     * 乐观锁插件
     */
    public OptimisticLockerInnerInterceptor optimisticLockerInnerInterceptor() {
        return new OptimisticLockerInnerInterceptor();
    }

    /**
     * 元对象字段填充控制器
     */
    @Bean
    public MetaObjectHandler metaObjectHandler() {
        return new InjectionMetaObjectHandler();
    }
}
