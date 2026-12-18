package com.a02.boot.demo;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.a02.boot.framework.web.config.WebBannerAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class StartupBannerTest {

    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("server.port", "0")
            .withProperty("local.server.port", "18083");

    @Test
    void showsDefaultLinksWithActualPort() {
        assertThat(banner()).contains("http://localhost:18083/swagger-ui.html",
                "http://localhost:18083/v3/api-docs");
    }

    @Test
    void usesBothCustomPathsUnderServletContext() {
        environment.withProperty("server.servlet.context-path", "/catalog")
                .withProperty("springdoc.api-docs.path", "/openapi.json")
                .withProperty("springdoc.swagger-ui.path", "/reference");
        assertThat(banner()).contains("http://localhost:18083/catalog/reference",
                        "http://localhost:18083/catalog/openapi.json")
                .doesNotContain("/v3/api-docs", "/swagger-ui.html");
    }

    @Test
    void disablingUiKeepsTheJsonLink() {
        environment.withProperty("springdoc.swagger-ui.enabled", "false");
        assertThat(banner()).contains("http://localhost:18083/v3/api-docs")
                .doesNotContain("Swagger UI");
    }

    @Test
    void disablingApiDocsHidesBothLinks() {
        environment.withProperty("springdoc.api-docs.enabled", "false");
        assertThat(banner()).contains("Local:").doesNotContain("API Docs", "Swagger UI");
    }

    @Test
    void respectsTheStarterSwitch() {
        environment.withProperty("a02.web.springdoc.enabled", "false");
        assertThat(banner()).contains("Local:").doesNotContain("API Docs", "Swagger UI");
    }

    @Test
    void showsHttpsLinksWithTheActualPortAndContext() {
        environment.withProperty("server.ssl.enabled", "true")
                .withProperty("server.servlet.context-path", "/catalog");
        assertThat(banner()).contains("https://localhost:18083/catalog/swagger-ui.html",
                        "https://localhost:18083/catalog/v3/api-docs")
                .doesNotContain("http://");
    }

    @Test
    void usesBootSslDefaultsWhenOnlyABundleIsConfigured() {
        environment.withProperty("server.ssl.bundle", "demo");
        assertThat(banner()).contains("https://localhost:18083/v3/api-docs")
                .doesNotContain("http://");
    }

    @Test
    void explicitDisableOverridesSslBundle() {
        environment.withProperty("server.ssl.bundle", "demo")
                .withProperty("server.ssl.enabled", "false");
        assertThat(banner()).contains("http://localhost:18083/v3/api-docs")
                .doesNotContain("https://");
    }

    @Test
    void rootContextDoesNotDuplicateTheSlashInDocLinks() {
        environment.withProperty("server.servlet.context-path", "/");
        assertThat(banner()).contains("http://localhost:18083/swagger-ui.html",
                        "http://localhost:18083/v3/api-docs")
                .doesNotContain(":18083//");
    }

    private String banner() {
        Logger logger = (Logger) LoggerFactory.getLogger(WebBannerAutoConfiguration.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            new WebBannerAutoConfiguration().startupBanner(environment).run(null);
            assertThat(appender.list).hasSize(1);
            return appender.list.get(0).getFormattedMessage();
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
