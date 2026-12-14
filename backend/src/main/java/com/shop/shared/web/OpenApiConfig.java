package com.shop.shared.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The API description at /api/v1/openapi (local only). The TypeScript client is generated from it
 * (LLD section 1, frontend {@code lib/api}).
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

  @Bean
  OpenAPI shopOpenApi() {
    return new OpenAPI().info(new Info()
        .title("HappyBag online shop API")
        .version("v1")
        .description("Base path /api/v1. Errors are application/problem+json with a code (LLD section 2)."));
  }

  /**
   * As in LLD section 8, a field is required unless it is marked optional: every property is required unless its
   * schema allows null ({@code @Nullable} or {@code @Schema(nullable = true)}).
   */
  @Bean
  OpenApiCustomizer fieldsRequiredUnlessNullable() {
    return api -> {
      Components components = api.getComponents();
      if (components == null || components.getSchemas() == null) {
        return;
      }
      for (Schema<?> schema : components.getSchemas().values()) {
        Map<String, Schema> properties = schema.getProperties();
        if (properties == null) {
          continue;
        }
        List<String> required = new ArrayList<>(schema.getRequired() == null ? List.of() : schema.getRequired());
        properties.forEach((name, property) -> {
          Set<String> types = property.getTypes();
          boolean nullable = Boolean.TRUE.equals(property.getNullable()) || (types != null && types.contains("null"));
          if (!nullable && !required.contains(name)) {
            required.add(name);
          }
        });
        schema.setRequired(required);
      }
    };
  }
}
