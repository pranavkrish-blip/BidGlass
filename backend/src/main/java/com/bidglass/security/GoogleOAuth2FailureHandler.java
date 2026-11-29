package com.bidglass.security;

import com.bidglass.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Redirects failed or cancelled Google OAuth2 logins cleanly back to the React login page.
 */
@Component
public class GoogleOAuth2FailureHandler implements AuthenticationFailureHandler {

    private final AppProperties appProperties;
    private final HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository;

    public GoogleOAuth2FailureHandler(AppProperties appProperties,
                                      HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository) {
        this.appProperties = appProperties;
        this.authorizationRequestRepository = authorizationRequestRepository;
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request,
                                        HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        authorizationRequestRepository.clearCookie(response);
        String frontendBase = appProperties.getFrontendUrl();
        if (frontendBase == null || frontendBase.isBlank()) {
            frontendBase = "http://localhost:5173";
        }
        frontendBase = frontendBase.replaceAll("/+$", "");
        String msg = URLEncoder.encode("Google sign-in could not be completed. Please try again.", StandardCharsets.UTF_8);
        response.sendRedirect(frontendBase + "/#/login?oauthError=" + msg);
    }
}
