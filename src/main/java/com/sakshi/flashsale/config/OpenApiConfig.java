package com.sakshi.flashsale.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

@Configuration
public class OpenApiConfig {

    private static final String BASIC_AUTH = "basicAuth";

    @Bean
    public OpenAPI flashSaleOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Flash Sale Platform API")
                .version("v1")
                .description("High-concurrency flash sale backend"))
        // Adds the "Authorize" button so Swagger can send email and password
                .components(new Components().addSecuritySchemes(BASIC_AUTH,
                new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")))
                .addSecurityItem(new SecurityRequirement().addList(BASIC_AUTH));
    }
}