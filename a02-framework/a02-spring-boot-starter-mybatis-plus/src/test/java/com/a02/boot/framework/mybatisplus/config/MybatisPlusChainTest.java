package com.a02.boot.framework.mybatisplus.config;

import com.a02.boot.framework.mybatisplus.handler.InjectionMetaObjectHandler;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MybatisPlusChainTest {

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({MybatisPlusAutoConfiguration.class,
            com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration.class})
    static class TestConfig {
    }

    interface Report {
        @Select("SELECT X FROM SYSTEM_RANGE(1, 5) ORDER BY X")
        List<Integer> ids(Page<Integer> page);
    }

    @Test
    void defaultRetainsPaginationAndOptimisticLocking() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(MybatisPlusAutoConfiguration.class);
            context.refresh();
            var plugins = context.getBean(MybatisPlusInterceptor.class).getInterceptors();
            assertEquals(2, plugins.size());
            assertTrue(plugins.stream().anyMatch(PaginationInnerInterceptor.class::isInstance));
            assertTrue(plugins.stream().anyMatch(OptimisticLockerInnerInterceptor.class::isInstance));
        }
    }

    @Test
    void anAdditionalChainDoesNotDisableDefaultsImplicitly() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean("extraChain", MybatisPlusInterceptor.class, MybatisPlusInterceptor::new);
            context.register(MybatisPlusAutoConfiguration.class);
            context.refresh();
            assertEquals(2, context.getBeansOfType(MybatisPlusInterceptor.class).size());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void applicationPaginatesExactlyOnce(boolean count) {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test",
                    Map.of("a02.mybatis-plus.default-interceptor.enabled", "false")));
            var db = new JdbcDataSource();
            db.setURL("jdbc:h2:mem:");
            context.registerBean(DataSource.class, () -> db);
            var custom = new MybatisPlusInterceptor();
            custom.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
            context.registerBean("reportChain", MybatisPlusInterceptor.class, () -> custom);
            context.register(TestConfig.class);
            context.refresh();

            var factory = context.getBean(SqlSessionFactory.class);
            factory.getConfiguration().addMapper(Report.class);
            try (var session = factory.openSession()) {
                var page = new Page<Integer>(2, 2, count);
                assertEquals(List.of(3, 4), session.getMapper(Report.class).ids(page));
                if (count) {
                    assertEquals(5L, page.getTotal());
                }
            }
            assertSame(custom, context.getBean(MybatisPlusInterceptor.class));
            assertInstanceOf(InjectionMetaObjectHandler.class, context.getBean(MetaObjectHandler.class));
        }
    }
}
