package com.vetmanager.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("dev")
class OpenApiConfig {

    @Bean
    OpenAPI vetManagerOpenApi() {
        return new OpenAPI().info(new Info()
                .title("VetManager API")
                .version("v1")
                .description("Contrato HTTP de VetManager"));
    }
}
