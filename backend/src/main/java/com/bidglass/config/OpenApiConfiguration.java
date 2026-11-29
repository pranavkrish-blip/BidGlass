package com.bidglass.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {
    @Bean
    public OpenAPI bidGlassOpenApi() {
        return new OpenAPI().servers(List.of(new Server().url("/").description("Current host"))).info(new Info()
                .title("BidGlass Auction API")
                .version("1.0.0")
                .description("Generated from the Spring MVC controllers and DTOs."));
    }
}
