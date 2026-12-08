package com.example.moviereview.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger UI metadata — available at http://localhost:8080/swagger-ui/index.html
 * springdoc scans the controllers and builds the docs automatically.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI movieReviewApiInfo() {
        return new OpenAPI().info(new Info()
                .title("Movie Review API")
                .version("1.0")
                .description("Week 12 individual project — movies with nested reviews. "
                        + "Spring Boot + Spring Data JPA + PostgreSQL + MapStruct + Lombok. "
                        + "All errors return a uniform {status, message, timestamp} body."));
    }
}
