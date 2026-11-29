package com.bidglass.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/** Adapts hosted PostgreSQL connection strings to JDBC without logging credentials. */
@Configuration(proxyBeanMethods = false)
@Profile("prod")
@ConditionalOnProperty(name = "DATABASE_URL")
public class RenderPostgresDataSourceConfiguration {

    @Bean
    public DataSource renderPostgresDataSource(Environment environment) {
        String jdbcUrl = environment.getProperty("DB_URL", "").trim();
        String username = environment.getProperty("DB_USER", "").trim();
        String password = environment.getProperty("DB_PASSWORD", "");

        if (jdbcUrl.isBlank()) {
            URI databaseUri;
            try {
                databaseUri = URI.create(environment.getRequiredProperty("DATABASE_URL"));
            } catch (IllegalArgumentException ex) {
                throw new IllegalStateException("DATABASE_URL must be a valid PostgreSQL connection URL.");
            }

            String scheme = databaseUri.getScheme();
            if (!("postgresql".equalsIgnoreCase(scheme) || "postgres".equalsIgnoreCase(scheme))
                    || databaseUri.getHost() == null
                    || databaseUri.getRawPath() == null
                    || databaseUri.getRawPath().length() < 2) {
                throw new IllegalStateException("DATABASE_URL must point to a PostgreSQL database.");
            }

            String userInfo = databaseUri.getRawUserInfo();
            if (userInfo != null) {
                int separator = userInfo.indexOf(':');
                if (username.isBlank() && separator >= 0) {
                    username = decode(userInfo.substring(0, separator));
                }
                if (password.isBlank() && separator >= 0) {
                    password = decode(userInfo.substring(separator + 1));
                }
            }

            String host = databaseUri.getHost();
            int port = databaseUri.getPort();
            jdbcUrl = "jdbc:postgresql://" + host + (port > 0 ? ":" + port : "")
                    + databaseUri.getRawPath()
                    + (databaseUri.getRawQuery() == null ? "" : "?" + databaseUri.getRawQuery());
        }

        if (username.isBlank() || password.isBlank()) {
            throw new IllegalStateException("PostgreSQL username and password are required; configure DB_USER and DB_PASSWORD.");
        }

        return DataSourceBuilder.create()
                .driverClassName("org.postgresql.Driver")
                .url(jdbcUrl)
                .username(username)
                .password(password)
                .build();
    }

    private static String decode(String value) {
        // In URI user-info, '+' is literal, unlike in form-encoded query values.
        return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
