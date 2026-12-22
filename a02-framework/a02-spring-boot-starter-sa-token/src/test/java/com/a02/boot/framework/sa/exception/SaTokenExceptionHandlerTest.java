package com.a02.boot.framework.sa.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import com.a02.boot.framework.sa.config.SaTokenAutoConfiguration;
import com.a02.boot.framework.web.config.WebAutoConfiguration;
import com.a02.boot.framework.web.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link SaTokenExceptionHandler} 自动装配与异常处理优先级测试。
 */
class SaTokenExceptionHandlerTest {

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    PropertyPlaceholderAutoConfiguration.class,
                    JacksonAutoConfiguration.class,
                    HttpMessageConvertersAutoConfiguration.class,
                    WebMvcAutoConfiguration.class,
                    DispatcherServletAutoConfiguration.class,
                    WebAutoConfiguration.class,
                    SaTokenAutoConfiguration.class
            ))
            .withUserConfiguration(TestControllerConfig.class);

    @Test
    void autoConfigurationRegistersSaTokenExceptionHandler() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(SaTokenExceptionHandler.class);
            assertThat(context).hasSingleBean(GlobalExceptionHandler.class);
        });
    }

    @Test
    void saTokenExceptionsTakePrecedenceOverGlobalExceptionHandler() throws Exception {
        contextRunner.run(context -> {
            MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).build();

            mockMvc.perform(get("/test-sa/not-login").param("type", NotLoginException.TOKEN_TIMEOUT))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(401))
                    .andExpect(jsonPath("$.message").value("登录已过期，请重新登录"));

            mockMvc.perform(get("/test-sa/not-login").param("type", NotLoginException.BE_REPLACED))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(401))
                    .andExpect(jsonPath("$.message").value("当前账号已在其他设备登录，您已被强制下线"));

            mockMvc.perform(get("/test-sa/not-login-null-type"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(401))
                    .andExpect(jsonPath("$.message").value("登录状态异常，请重新登录"));

            mockMvc.perform(get("/test-sa/not-permission"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(403));

            mockMvc.perform(get("/test-sa/not-role"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(403));
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class TestControllerConfig {
        @RestController
        static class DummyAuthController {
            @GetMapping("/test-sa/not-login")
            void notLogin(@RequestParam("type") String type) {
                throw NotLoginException.newInstance("login", type, "token", null);
            }

            @GetMapping("/test-sa/not-login-null-type")
            void notLoginNullType() {
                throw new NotLoginException("missing type", "login", null);
            }

            @GetMapping("/test-sa/not-permission")
            void notPermission() {
                throw new NotPermissionException("system:user:edit", "login");
            }

            @GetMapping("/test-sa/not-role")
            void notRole() {
                throw new NotRoleException("admin", "login");
            }
        }
    }
}
