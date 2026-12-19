package com.a02.boot.demo;

import com.a02.boot.framework.web.config.SpringDocAutoConfiguration;
import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.AssertionsForInterfaceTypes.assertThat;

/**
 *
 */
public class SpringDocAutoConfigurationTest {


    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withAllowBeanDefinitionOverriding(false)
            .withConfiguration(AutoConfigurations.of(SpringDocAutoConfiguration.class));

    @Test
    void createsDefaultDocumentFromProperties() {
        runner.withPropertyValues("a02.web.springdoc.title=Demo API").run(context -> {
            assertThat(context).hasSingleBean(OpenAPI.class);
            assertThat(context.getBean(OpenAPI.class).getInfo().getTitle()).isEqualTo("Demo API");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"openAPI", "customDocument"})
    void keepsApplicationDocumentAndStillConfiguresGroups(String beanName) {
        OpenAPI document = new OpenAPI();
        runner.withBean(beanName, OpenAPI.class, () -> document).run(context -> {
            assertThat(context).hasSingleBean(OpenAPI.class).hasBean("groupedOpenApis");
            assertThat(context.getBean(OpenAPI.class)).isSameAs(document);
        });
    }

    @Test
    void respectsDisabledFlag() {
        runner.withPropertyValues("a02.web.springdoc.enabled=false").run(context ->
                assertThat(context).doesNotHaveBean(OpenAPI.class).doesNotHaveBean("groupedOpenApis"));
    }
}
