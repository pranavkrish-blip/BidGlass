package com.bidglass.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Fails startup when production is missing required security and connection settings. */
@Component
@Profile("prod")
public class ProductionConfigurationCheck implements ApplicationRunner {
    private final AppProperties appProperties;
    private final Environment environment;

    public ProductionConfigurationCheck(AppProperties appProperties, Environment environment) {
        this.appProperties = appProperties;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        require("DB_URL");
        require("DB_USER");
        require("DB_PASSWORD");
        require("ADMIN_EMAILS");
        require("APP_CORS_ORIGINS");
        String dbUrl = environment.getProperty("DB_URL", "");
        if (!dbUrl.startsWith("jdbc:postgresql:")) {
            throw new IllegalStateException("Production DB_URL must use jdbc:postgresql.");
        }
        String jwtSecret = appProperties.getJwt().getSecret();
        if (jwtSecret == null || jwtSecret.length() < 32) {
            throw new IllegalStateException("Production JWT_SECRET must contain at least 32 characters.");
        }
        if (appProperties.getAdmin().getEmailList().isEmpty()) {
            throw new IllegalStateException("Production ADMIN_EMAILS must contain at least one address.");
        }
        if (appProperties.getCors().getOriginList().isEmpty()) {
            throw new IllegalStateException("Production APP_CORS_ORIGINS must contain at least one origin.");
        }
    }

    private void require(String name) {
        String value = environment.getProperty(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Required production setting " + name + " is missing.");
        }
    }
}
