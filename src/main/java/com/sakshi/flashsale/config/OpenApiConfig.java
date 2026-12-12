package com.sakshi.flashsale.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI flashSaleOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Flash Sale Platform API")
                .version("v1")
                .description("High-concurrency flash sale backend"));
    }
}