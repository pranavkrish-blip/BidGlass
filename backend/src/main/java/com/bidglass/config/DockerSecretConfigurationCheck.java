package com.bidglass.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Checks Docker-mounted credentials without ever logging their contents.
 */
@Component
@Profile("docker")
public class DockerSecretConfigurationCheck implements ApplicationRunner {
    private static final List<String> REQUIRED_FILES = List.of(
            "google_client_id",
            "google_client_secret",
            "jwt_secret"
    );

    private final AppProperties appProperties;
    private final Environment environment;

    public DockerSecretConfigurationCheck(AppProperties appProperties, Environment environment) {
        this.appProperties = appProperties;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (String name : REQUIRED_FILES) {
            Path path = Path.of("/run/secrets", name);
            if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
                throw new IllegalStateException("Required Docker secret file /run/secrets/" + name + " is missing or unreadable.");
            }
            try {
                if (Files.readString(path).isBlank()) {
                    throw new IllegalStateException("Required Docker secret file /run/secrets/" + name + " is empty.");
                }
            } catch (java.io.IOException ex) {
                throw new IllegalStateException("Required Docker secret file /run/secrets/" + name + " cannot be read.");
            }
        }

        if (appProperties.getGoogle().getClientId() == null
                || appProperties.getGoogle().getClientId().isBlank()
                || "missing-google-client-id".equals(appProperties.getGoogle().getClientId())) {
            throw new IllegalStateException("Google OAuth client ID was not resolved from /run/secrets/google_client_id.");
        }
        String clientSecret = environment.getProperty("spring.security.oauth2.client.registration.google.client-secret", "");
        if (clientSecret.isBlank() || "missing-google-client-secret".equals(clientSecret)) {
            throw new IllegalStateException("Google OAuth client secret was not resolved from /run/secrets/google_client_secret.");
        }
        String jwtSecret = appProperties.getJwt().getSecret();
        if (jwtSecret == null || jwtSecret.length() < 32 || "missing-jwt-secret-configure-compose-secrets".equals(jwtSecret)) {
            throw new IllegalStateException("JWT signing secret from /run/secrets/jwt_secret must contain at least 32 characters.");
        }
    }
}
