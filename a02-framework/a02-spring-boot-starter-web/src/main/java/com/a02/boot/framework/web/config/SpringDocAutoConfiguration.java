package com.a02.boot.framework.web.config;

import com.a02.boot.framework.web.config.properties.SpringDocProperties;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.ExternalDocumentation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.util.List;

/**
 * SpringDoc API 文档自动配置
 */
@AutoConfiguration
@ConditionalOnClass(OpenAPI.class)
@EnableConfigurationProperties(SpringDocProperties.class)
@ConditionalOnProperty(prefix = "a02.web.springdoc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SpringDocAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(OpenAPI.class)
    public OpenAPI openAPI(SpringDocProperties properties) {
        OpenAPI openAPI = new OpenAPI()
                .info(buildInfo(properties));

        // 外部文档
        if (properties.getExternalDocs() != null) {
            openAPI.externalDocs(new ExternalDocumentation()
                    .description(properties.getExternalDocs().getDescription())
                    .url(properties.getExternalDocs().getUrl()));
        }

        // 安全配置
        if (properties.getSecurity().isEnabled()) {
            String schemeName = properties.getSecurity().getSchemeName();
            openAPI.components(new Components()
                            .addSecuritySchemes(schemeName, new SecurityScheme()
                                    .type(SecurityScheme.Type.HTTP)
                                    .scheme("bearer")
                                    .bearerFormat("JWT")
                                    .name(properties.getSecurity().getHeaderName())
                                    .in(SecurityScheme.In.HEADER)))
                    .addSecurityItem(new SecurityRequirement().addList(schemeName));
        }

        return openAPI;
    }

    /**
     * 构建 API 信息
     */
    private Info buildInfo(SpringDocProperties properties) {
        Info info = new Info()
                .title(properties.getTitle())
                .description(properties.getDescription())
                .version(properties.getVersion());

        // 服务条款
        if (properties.getTermsOfService() != null) {
            info.termsOfService(properties.getTermsOfService());
        }

        // 联系人
        SpringDocProperties.Contact contactProps = properties.getContact();
        if (contactProps != null) {
            info.contact(new Contact()
                    .name(contactProps.getName())
                    .email(contactProps.getEmail())
                    .url(contactProps.getUrl()));
        }

        // 许可证
        SpringDocProperties.License licenseProps = properties.getLicense();
        if (licenseProps != null) {
            info.license(new License()
                    .name(licenseProps.getName())
                    .url(licenseProps.getUrl()));
        }

        return info;
    }

    /**
     * 根据配置创建分组
     */
    @Bean
    public List<GroupedOpenApi> groupedOpenApis(SpringDocProperties properties,
                                                ObjectProvider<GroupedOpenApiCustomizer> customizers) {
        List<SpringDocProperties.Group> groups = properties.getGroups();

        // 如果没有配置分组，创建默认分组
        if (groups.isEmpty()) {
            GroupedOpenApi.Builder builder = GroupedOpenApi.builder()
                    .group("default")
                    .displayName("全部接口")
                    .pathsToMatch("/**");

            customizers.orderedStream().forEach(c -> c.customize(builder));
            return List.of(builder.build());
        }

        // 根据配置创建分组
        return groups.stream()
                .map(group -> {
                    GroupedOpenApi.Builder builder = GroupedOpenApi.builder()
                            .group(group.getName())
                            .displayName(group.getDisplayName() != null ? group.getDisplayName() : group.getName())
                            .pathsToMatch(group.getPathsToMatch().toArray(new String[0]));

                    if (!group.getPackagesToScan().isEmpty()) {
                        builder.packagesToScan(group.getPackagesToScan().toArray(new String[0]));
                    }

                    customizers.orderedStream().forEach(c -> c.customize(builder));
                    return builder.build();
                })
                .toList();
    }

    /**
     * 分组自定义接口
     */
    @FunctionalInterface
    public interface GroupedOpenApiCustomizer {
        void customize(GroupedOpenApi.Builder builder);
    }
}
