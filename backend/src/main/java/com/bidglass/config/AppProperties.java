package com.bidglass.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
import java.util.List;

/**
 * Typed configuration properties bound from application.yml (`app.*`).
 */
@Configuration
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Google google = new Google();
    private Admin admin = new Admin();
    private Cors cors = new Cors();
    private String frontendUrl = "http://localhost:5173";
    private boolean demoMode = true;

    public Jwt getJwt() { return jwt; }
    public void setJwt(Jwt jwt) { this.jwt = jwt; }

    public Google getGoogle() { return google; }
    public void setGoogle(Google google) { this.google = google; }

    public Admin getAdmin() { return admin; }
    public void setAdmin(Admin admin) { this.admin = admin; }

    public Cors getCors() { return cors; }
    public void setCors(Cors cors) { this.cors = cors; }

    public String getFrontendUrl() { return frontendUrl; }
    public void setFrontendUrl(String frontendUrl) { this.frontendUrl = frontendUrl; }

    public boolean isDemoMode() { return demoMode; }
    public void setDemoMode(boolean demoMode) { this.demoMode = demoMode; }

    public static class Jwt {
        private String secret;
        private long expirationMs = 86400000L;
        private String cookieName = "bg_session";
        private boolean secureCookie;

        public String getSecret() { return secret; }
        public void setSecret(String secret) { this.secret = secret; }

        public long getExpirationMs() { return expirationMs; }
        public void setExpirationMs(long expirationMs) { this.expirationMs = expirationMs; }

        public String getCookieName() { return cookieName; }
        public void setCookieName(String cookieName) { this.cookieName = cookieName; }

        public boolean isSecureCookie() { return secureCookie; }
        public void setSecureCookie(boolean secureCookie) { this.secureCookie = secureCookie; }
    }

    public static class Google {
        private String clientId = "";

        public String getClientId() { return clientId; }
        public void setClientId(String clientId) { this.clientId = clientId; }
    }

    public static class Admin {
        private String emails = "";

        public String getEmails() { return emails; }
        public void setEmails(String emails) { this.emails = emails; }

        public List<String> getEmailList() {
            if (emails == null || emails.isBlank()) {
                return List.of();
            }
            return Arrays.stream(emails.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .map(String::toLowerCase)
                    .toList();
        }
    }

    public static class Cors {
        private String origins = "";

        public String getOrigins() { return origins; }
        public void setOrigins(String origins) { this.origins = origins; }

        public List<String> getOriginList() {
            if (origins == null || origins.isBlank()) {
                return List.of();
            }
            return Arrays.stream(origins.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
        }
    }
}


