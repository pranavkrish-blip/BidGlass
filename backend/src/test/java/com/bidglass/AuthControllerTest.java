package com.bidglass;

import com.bidglass.config.AppProperties;
import com.bidglass.security.GoogleTokenVerifier;
import com.bidglass.security.GoogleTokenVerifier.VerifiedGoogleUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerTest {

    @TestConfiguration
    static class StubGoogleConfig {
        @Bean
        @Primary
        GoogleTokenVerifier stubGoogleTokenVerifier(AppProperties props) {
            return new GoogleTokenVerifier(props) {
                @Override
                public VerifiedGoogleUser verify(String idTokenString) {
                    if ("valid-google-token".equals(idTokenString)) {
                        return new VerifiedGoogleUser("sub-123", "google.user@test.local", "Google User", "https://example.com/a.png", true);
                    }
                    if ("admin-google-token".equals(idTokenString)) {
                        return new VerifiedGoogleUser("sub-admin", "admin@bidglass.local", "Admin User", null, true);
                    }
                    if ("unverified-google-token".equals(idTokenString)) {
                        return new VerifiedGoogleUser("sub-unverified", "admin@bidglass.local", "Admin User", null, false);
                    }
                    return super.verify(idTokenString);
                }
            };
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registerLoginMeAndLogoutFlow() throws Exception {
        String email = "alice." + System.currentTimeMillis() + "@test.local";

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Alice",
                                "email", email,
                                "password", "StrongPass123"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(cookie().exists("bg_session"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.role").value("USER"))
                .andReturn();

        Cookie sessionCookie = regResult.getResponse().getCookie("bg_session");

        mockMvc.perform(get("/api/auth/me").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email));

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "WrongPassword"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "StrongPass123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("bg_session"));

        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge("bg_session", 0));
    }

    @Test
    void repeatedRegistrationAttemptsForOneEmailAreRateLimited() throws Exception {
        String email = "registration.limit." + System.nanoTime() + "@test.local";
        String body = objectMapper.writeValueAsString(Map.of(
                "name", "Registration Test",
                "email", email,
                "password", "StrongPass123"
        ));

        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        for (int i = 0; i < 9; i++) {
            mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
        }
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void googleLoginCreatesVerifiedUserWithoutAdminPrivileges() throws Exception {
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("credential", "valid-google-token"))))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("bg_session"))
                .andExpect(jsonPath("$.data.role").value("USER"));
    }

    @Test
    void passwordRegistrationCannotClaimConfiguredAdminEmail() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Admin Claim",
                                "email", "admin@bidglass.local",
                                "password", "StrongPass123"
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void unverifiedGoogleEmailCannotCreateConfiguredAdmin() throws Exception {
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("credential", "unverified-google-token"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void configuredAdminMustUseEmailAndPasswordInsteadOfGoogle() throws Exception {
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("credential", "admin-google-token"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
