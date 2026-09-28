package com.smartmall.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI smartMallOpenApi() {
        return new OpenAPI().info(new Info()
                .title("SmartMall-QA API")
                .version("V1")
                .description("SmartMall backend APIs for development and automated testing."));
    }
}
