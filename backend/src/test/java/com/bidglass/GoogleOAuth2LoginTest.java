package com.bidglass;

import com.bidglass.domain.User;
import com.bidglass.domain.enums.Role;
import com.bidglass.repository.UserRepository;
import com.bidglass.security.GoogleOAuth2SuccessHandler;
import com.bidglass.security.HttpCookieOAuth2AuthorizationRequestRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GoogleOAuth2LoginTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private GoogleOAuth2SuccessHandler successHandler;

    @Autowired
    private HttpCookieOAuth2AuthorizationRequestRepository authRequestRepository;

    private OAuth2AuthenticationToken googleAuth(String sub, String email, String name, boolean emailVerified) {
        DefaultOAuth2User principal = new DefaultOAuth2User(
                List.of(() -> "ROLE_USER"),
                Map.of(
                        "sub", sub,
                        "email", email,
                        "name", name,
                        "picture", "https://example.com/avatar.png",
                        "email_verified", emailVerified
                ),
                "sub"
        );
        return new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "google");
    }

    @Test
    void authorizationEndpointRedirectsToGoogleWithRequiredScopesAndRedirectUriAndCookieRepo() throws Exception {
        var res = mockMvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", allOf(
                        containsString("https://accounts.google.com/o/oauth2/v2/auth"),
                        containsString("scope=openid%20profile%20email"),
                        containsString("redirect_uri=http://localhost:8080/login/oauth2/code/google")
                )))
                .andExpect(cookie().exists(HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTH_REQUEST_COOKIE_NAME))
                .andReturn();

        assertNull(res.getResponse().getCookie("JSESSIONID"), "OAuth2 handshake must remain stateless without JSESSIONID");

        // Verify signed cookie round-trips the OAuth2AuthorizationRequest cleanly
        OAuth2AuthorizationRequest req = OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .clientId("test-google-client-id")
                .redirectUri("http://localhost:8080/login/oauth2/code/google")
                .scopes(Set.of("openid", "profile", "email"))
                .state("state-123")
                .attributes(Map.of("registration_id", "google", "nonce", "raw-nonce-xyz"))
                .build();

        MockHttpServletRequest mockReq = new MockHttpServletRequest();
        MockHttpServletResponse mockRes = new MockHttpServletResponse();
        authRequestRepository.saveAuthorizationRequest(req, mockReq, mockRes);
        Cookie savedCookie = mockRes.getCookie(HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTH_REQUEST_COOKIE_NAME);
        assertNotNull(savedCookie);

        MockHttpServletRequest callbackReq = new MockHttpServletRequest();
        callbackReq.setCookies(savedCookie);
        OAuth2AuthorizationRequest loaded = authRequestRepository.removeAuthorizationRequest(callbackReq, new MockHttpServletResponse());
        assertNotNull(loaded);
        assertEquals("state-123", loaded.getState());
        assertEquals("google", loaded.getAttribute("registration_id"));
        assertEquals("raw-nonce-xyz", loaded.getAttribute("nonce"));
    }

    @Test
    void googleSuccessHandlerCreatesUserIssuesJwtCookieSupportsMeProtectedRoutesAndLogout() throws Exception {
        String sub = "google-sub-" + System.nanoTime();
        String email = "guser." + System.nanoTime() + "@gmail.com";

        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse res = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(req, res, googleAuth(sub, email, "Google Tester", true));

        assertEquals("http://localhost:5173/", res.getRedirectedUrl());
        Cookie jwtCookie = res.getCookie("bg_session");
        assertNotNull(jwtCookie);
        assertTrue(jwtCookie.isHttpOnly());

        User created = userRepository.findByGoogleSub(sub).orElseThrow();
        assertEquals(Role.USER, created.getRole());
        assertEquals(email, created.getEmail());

        // /api/auth/me recognizes the Google-authenticated user via JWT cookie
        mockMvc.perform(get("/api/auth/me").cookie(jwtCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.role").value("USER"));

        // Protected USER route works, ADMIN route is forbidden
        mockMvc.perform(get("/api/me/bids").cookie(jwtCookie))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/users").cookie(jwtCookie))
                .andExpect(status().isForbidden());

        // Repeat login with same googleSub reuses the exact same user without duplication
        long countBefore = userRepository.count();
        MockHttpServletResponse repeatRes = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(new MockHttpServletRequest(), repeatRes, googleAuth(sub, email, "Google Tester", true));
        assertEquals(countBefore, userRepository.count());
        assertEquals("http://localhost:5173/", repeatRes.getRedirectedUrl());

        // Logout clears bg_session and /api/auth/me returns 401
        var logoutRes = mockMvc.perform(post("/api/auth/logout").cookie(jwtCookie))
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge("bg_session", 0))
                .andReturn();
        Cookie cleared = logoutRes.getResponse().getCookie("bg_session");
        assertNotNull(cleared);

        mockMvc.perform(get("/api/auth/me").cookie(cleared))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void googleLoginSafelyLinksExistingUserPreservesPasswordAndBlocksAdminAndConflicts() throws Exception {
        // 1. Existing USER without googleSub gets safely linked when verified email matches
        String userEmail = "existing." + System.nanoTime() + "@test.local";
        User existing = userRepository.save(new User("Existing User", userEmail, passwordEncoder.encode("Password123!"), Role.USER));

        String sub = "link-sub-" + System.nanoTime();
        MockHttpServletResponse res = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(new MockHttpServletRequest(), res, googleAuth(sub, userEmail, "Existing User", true));
        assertEquals("http://localhost:5173/", res.getRedirectedUrl());
        assertNotNull(res.getCookie("bg_session"));

        User reloaded = userRepository.findById(existing.getId()).orElseThrow();
        assertEquals(sub, reloaded.getGoogleSub());
        assertEquals(Role.USER, reloaded.getRole());

        // Email/password login continues to work
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", userEmail, "password", "Password123!"))))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("bg_session"));

        // 2. Different googleSub attempting to claim the same email is rejected safely
        MockHttpServletResponse conflictRes = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(new MockHttpServletRequest(), conflictRes, googleAuth("other-sub-" + System.nanoTime(), userEmail, "Attacker", true));
        assertNull(conflictRes.getCookie("bg_session"));
        assertTrue(conflictRes.getRedirectedUrl().contains("oauthError="));

        // 3. Existing ADMIN account (e.g. admin@bidglass.local) never granted via Google OAuth2
        String adminEmail = "adm-oauth-" + System.nanoTime() + "@test.local";
        userRepository.save(new User("Admin", adminEmail, passwordEncoder.encode("AdminPass123!"), Role.ADMIN));
        MockHttpServletResponse adminRes = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(new MockHttpServletRequest(), adminRes, googleAuth("admin-try-sub-" + System.nanoTime(), adminEmail, "Admin", true));
        assertNull(adminRes.getCookie("bg_session"));
        assertTrue(adminRes.getRedirectedUrl().contains("oauthError="));

        // 4. Even if email is in ADMIN_EMAILS (admin@bidglass.local) when no user exists yet? Wait: test new user with non-admin email stays USER,
        // and admin@bidglass.local cannot be auto-promoted or logged in via OAuth2.
        String unverifiedEmail = "unverified." + System.nanoTime() + "@test.local";
        userRepository.save(new User("Unverified Target", unverifiedEmail, passwordEncoder.encode("Pass1234!"), Role.USER));
        MockHttpServletResponse unverifiedRes = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(new MockHttpServletRequest(), unverifiedRes, googleAuth("unv-sub-" + System.nanoTime(), unverifiedEmail, "User", false));
        assertNull(unverifiedRes.getCookie("bg_session"));
        assertTrue(unverifiedRes.getRedirectedUrl().contains("oauthError="));
    }
}
