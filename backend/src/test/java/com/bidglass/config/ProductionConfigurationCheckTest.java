package com.bidglass.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class ProductionConfigurationCheckTest {
    private ProductionConfigurationCheck checker(MockEnvironment env, String secret, String admins, String origins) {
        AppProperties props = new AppProperties();
        props.getJwt().setSecret(secret);
        props.getAdmin().setEmails(admins);
        props.getCors().setOrigins(origins);
        return new ProductionConfigurationCheck(props, env);
    }

    private MockEnvironment validEnvironment() {
        return new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://localhost/bidglass")
                .withProperty("DB_USER", "bidglass")
                .withProperty("DB_PASSWORD", "test-only-value")
                .withProperty("ADMIN_EMAILS", "admin@example.test")
                .withProperty("APP_CORS_ORIGINS", "https://example.test");
    }

    @Test
    void acceptsCompleteProductionConfiguration() {
        assertDoesNotThrow(() -> checker(validEnvironment(), "x".repeat(32), "admin@example.test", "https://example.test")
                .run(new DefaultApplicationArguments(new String[0])));
    }

    @Test
    void rejectsMissingDatabasePassword() {
        MockEnvironment env = validEnvironment().withProperty("DB_PASSWORD", " ");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> checker(env, "x".repeat(32), "admin@example.test", "https://example.test")
                        .run(new DefaultApplicationArguments(new String[0])));
        assertTrue(error.getMessage().contains("DB_PASSWORD"));
    }

    @Test
    void rejectsShortJwtSecret() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> checker(validEnvironment(), "too-short", "admin@example.test", "https://example.test")
                        .run(new DefaultApplicationArguments(new String[0])));
        assertTrue(error.getMessage().contains("JWT_SECRET"));
    }

    @Test
    void rejectsNonPostgresProductionUrl() {
        MockEnvironment env = validEnvironment().withProperty("DB_URL", "jdbc:h2:mem:prod");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> checker(env, "x".repeat(32), "admin@example.test", "https://example.test")
                        .run(new DefaultApplicationArguments(new String[0])));
        assertTrue(error.getMessage().contains("jdbc:postgresql"));
    }
}
