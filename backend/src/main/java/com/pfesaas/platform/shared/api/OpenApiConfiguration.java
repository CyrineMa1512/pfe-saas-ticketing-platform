package com.pfesaas.platform.shared.api;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {

    @Bean
    OpenAPI ticketingOpenApi() {
        ObjectSchema problemSchema = new ObjectSchema();
        problemSchema.addProperty("type", new StringSchema());
        problemSchema.addProperty("title", new StringSchema());
        problemSchema.addProperty("status", new IntegerSchema());
        problemSchema.addProperty("detail", new StringSchema());
        problemSchema.addProperty("instance", new StringSchema());
        return new OpenAPI()
                .info(new Info()
                        .title("Ticketing Platform API")
                        .version("v1")
                        .description("REST API for tenant-isolated ticket management."))
                .components(new Components().addSchemas("ApiProblem", problemSchema));
    }

    @Bean
    GroupedOpenApi identityApi() {
        return group("Identity", "/api/v1/auth/**");
    }

    @Bean
    GroupedOpenApi platformTenantApi() {
        return GroupedOpenApi.builder()
                .group("Platform tenants")
                .pathsToMatch("/api/v1/platform/tenants", "/api/v1/platform/tenants/**")
                .pathsToExclude("/api/v1/platform/tenants/*/subscriptions/**")
                .addOpenApiCustomizer(this::documentCommonErrors)
                .build();
    }

    @Bean
    GroupedOpenApi catalogApi() {
        return group("Catalog", "/api/v1/platform/catalog/**", "/api/v1/platform/subscription-plans/**");
    }

    @Bean
    GroupedOpenApi subscriptionApi() {
        return group(
                "Subscriptions",
                "/api/v1/platform/tenants/*/subscriptions",
                "/api/v1/platform/tenants/*/subscriptions/**",
                "/api/v1/tenants/*/subscription",
                "/api/v1/tenants/*/subscription/**");
    }

    @Bean
    GroupedOpenApi membershipApi() {
        return group("Memberships", "/api/v1/tenants/*/members", "/api/v1/tenants/*/members/**");
    }

    @Bean
    GroupedOpenApi ticketApi() {
        return group("Tickets", "/api/v1/tenants/*/tickets", "/api/v1/tenants/*/tickets/**");
    }

    @Bean
    GroupedOpenApi auditApi() {
        return group(
                "Audit logs",
                "/api/v1/platform/audit-logs",
                "/api/v1/platform/audit-logs/**",
                "/api/v1/tenants/*/audit-logs",
                "/api/v1/tenants/*/audit-logs/**");
    }

    @Bean
    GroupedOpenApi dashboardApi() {
        return group("Dashboards", "/api/v1/platform/dashboard", "/api/v1/tenants/*/dashboard");
    }

    @Bean
    GroupedOpenApi notificationApi() {
        return group(
                "Notifications",
                "/api/v1/tenants/*/notifications",
                "/api/v1/tenants/*/notifications/**");
    }

    private GroupedOpenApi group(String name, String... paths) {
        return GroupedOpenApi.builder()
                .group(name)
                .pathsToMatch(paths)
                .addOpenApiCustomizer(this::documentCommonErrors)
                .build();
    }

    private void documentCommonErrors(OpenAPI openApi) {
        openApi.getPaths().forEach((path, pathItem) -> pathItem.readOperationsMap().forEach((method, operation) -> {
            ApiResponses responses = operation.getResponses();
            if (responses == null) {
                responses = new ApiResponses();
                operation.setResponses(responses);
            }
            addErrorResponse(responses, "400", "Invalid request or validation failure.");
            addErrorResponse(responses, "401", "Authentication is required or the session is invalid.");
            addErrorResponse(responses, "403", "The authenticated user is not authorized for this operation.");
            if (path.contains("/tenants/") || path.contains("/platform/")) {
                addErrorResponse(responses, "404", "The resource was not found or is not accessible.");
            }
            if (method != PathItem.HttpMethod.GET && method != PathItem.HttpMethod.HEAD) {
                addErrorResponse(responses, "409", "The requested operation conflicts with current domain state.");
            }
        }));
    }

    private void addErrorResponse(ApiResponses responses, String code, String description) {
        if (responses.containsKey(code)) {
            return;
        }
        Schema<?> schema = new Schema<>().$ref("#/components/schemas/ApiProblem");
        responses.addApiResponse(
                code,
                new ApiResponse()
                        .description(description)
                        .content(new Content().addMediaType(
                                "application/problem+json", new MediaType().schema(schema))));
    }
}
