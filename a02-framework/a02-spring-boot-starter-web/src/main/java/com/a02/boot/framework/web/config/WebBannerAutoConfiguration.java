package com.a02.boot.framework.web.config;

import com.a02.boot.framework.web.config.properties.BannerProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.web.server.Ssl;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.util.ClassUtils;

import java.net.InetAddress;

/**
 * 启动 Banner 自动配置
 *
 * <p>只负责打印应用自身的访问地址与文档入口，不探测其他 starter 的配置项。
 * 端口在运行时从 {@code local.server.port} 读取，兼容 {@code server.port=0} 的随机端口场景。
 *
 * <p>{@link ConditionalOnWebApplication} 的 {@code type} 有三个取值：
 * <ul>
 *   <li>{@code ANY}（默认值）：任意 Web 应用都匹配，包括 WebFlux，以及只持有
 *       {@code GenericWebApplicationContext} 的非服务端 Web 场景；</li>
 *   <li>{@code SERVLET}：仅匹配 Servlet 栈（Spring MVC + Tomcat / Jetty / Undertow）；</li>
 *   <li>{@code REACTIVE}：仅匹配 Reactive 栈（Spring WebFlux）。</li>
 * </ul>
 *
 * <p>这里限定为 {@code SERVLET}：banner 读取的 {@code server.servlet.context-path}
 * 是 Servlet 专有配置，在 WebFlux 下没有意义，因此不在 reactive 应用中装配，避免打印错误地址。
 */
@Slf4j
@AutoConfiguration
@EnableConfigurationProperties(BannerProperties.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "a02.web.banner", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WebBannerAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public StartupBanner startupBanner(Environment environment) {
        return new StartupBanner(environment);
    }

    /**
     * 启动完成后打印访问地址的 Runner
     */
    public static class StartupBanner implements ApplicationRunner, Ordered {

        private final Environment environment;

        StartupBanner(Environment environment) {
            this.environment = environment;
        }

        @Override
        public int getOrder() {
            // 业务 Runner 先执行，Banner 最后打印，避免被业务日志冲散
            return Ordered.LOWEST_PRECEDENCE;
        }

        @Override
        public void run(ApplicationArguments args) {
            try {
                String contextPath = environment.getProperty("server.servlet.context-path", "");
                if ("/".equals(contextPath)) {
                    contextPath = "";
                }
                // 只配置 SSL bundle 时也沿用 Spring Boot 的默认启用规则。
                Ssl ssl = Binder.get(environment).bind("server.ssl", Ssl.class).orElse(null);
                String scheme = Ssl.isEnabled(ssl) ? "https" : "http";
                String appName = environment.getProperty("spring.application.name", "application");
                String localUrl = scheme + "://localhost:" + resolvePort() + contextPath;

                StringBuilder banner = new StringBuilder()
                        .append(System.lineSeparator())
                        .append("----------------------------------------------------------").append(System.lineSeparator())
                        .append("  Application: ").append(appName).append(" is running!").append(System.lineSeparator())
                        .append("----------------------------------------------------------").append(System.lineSeparator())
                        .append("  Local:       ").append(localUrl).append(System.lineSeparator());

                String networkUrl = buildNetworkUrl(scheme, contextPath);
                if (networkUrl != null) {
                    banner.append("  Network:     ").append(networkUrl).append(System.lineSeparator());
                }

                if (isSpringDocEnabled()) {
                    if (environment.getProperty("springdoc.swagger-ui.enabled", Boolean.class, Boolean.TRUE)) {
                        banner.append("  Swagger UI:  ").append(localUrl)
                                .append(environment.getProperty("springdoc.swagger-ui.path", "/swagger-ui.html"))
                                .append(System.lineSeparator());
                    }
                    banner.append("  API Docs:    ").append(localUrl)
                            .append(environment.getProperty("springdoc.api-docs.path", "/v3/api-docs"))
                            .append(System.lineSeparator());
                }

                banner.append("----------------------------------------------------------");

                log.info(banner.toString());
            } catch (Exception e) {
                log.warn("Failed to print startup banner", e);
            }
        }

        /**
         * 优先使用 WebServer 实际监听的端口，兼容 server.port=0
         */
        private int resolvePort() {
            Integer localPort = environment.getProperty("local.server.port", Integer.class);
            if (localPort != null) {
                return localPort;
            }
            return environment.getProperty("server.port", Integer.class, 8080);
        }

        /**
         * 构建局域网访问地址，多网卡/容器环境下解析失败时不打印该行
         */
        private String buildNetworkUrl(String scheme, String contextPath) {
            try {
                String ip = InetAddress.getLocalHost().getHostAddress();
                return scheme + "://" + ip + ":" + resolvePort() + contextPath;
            } catch (Exception e) {
                return null;
            }
        }

        /**
         * 关闭 API 文档时不打印两个入口。单独关闭 Swagger UI 时，JSON 文档仍可访问。
         */
        private boolean isSpringDocEnabled() {
            return ClassUtils.isPresent("io.swagger.v3.oas.models.OpenAPI", getClass().getClassLoader())
                    && environment.getProperty("a02.web.springdoc.enabled", Boolean.class, Boolean.TRUE)
                    && environment.getProperty("springdoc.api-docs.enabled", Boolean.class, Boolean.TRUE);
        }
    }
}
