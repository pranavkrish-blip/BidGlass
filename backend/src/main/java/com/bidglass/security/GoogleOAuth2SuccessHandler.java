package com.bidglass.security;

import com.bidglass.config.AppProperties;
import com.bidglass.domain.User;
import com.bidglass.exception.AuctionException;
import com.bidglass.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Handles successful Google OAuth2 logins by creating/locating the BidGlass user,
 * issuing the existing bg_session HttpOnly JWT cookie, and redirecting to the React homepage.
 */
@Component
public class GoogleOAuth2SuccessHandler implements AuthenticationSuccessHandler {

    private final AuthService authService;
    private final JwtService jwtService;
    private final AppProperties appProperties;
    private final HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository;

    public GoogleOAuth2SuccessHandler(AuthService authService,
                                      JwtService jwtService,
                                      AppProperties appProperties,
                                      HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository) {
        this.authService = authService;
        this.jwtService = jwtService;
        this.appProperties = appProperties;
        this.authorizationRequestRepository = authorizationRequestRepository;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        authorizationRequestRepository.clearCookie(response);

        String frontendBase = normalizeFrontendBase();
        if (!(authentication.getPrincipal() instanceof OAuth2User oauth2User)) {
            redirectWithError(response, frontendBase, "Google authentication returned an unexpected user payload.");
            return;
        }

        String sub = oauth2User.getAttribute("sub");
        String email = oauth2User.getAttribute("email");
        String name = oauth2User.getAttribute("name");
        String picture = oauth2User.getAttribute("picture");
        Boolean verifiedObj = oauth2User.getAttribute("email_verified");
        boolean emailVerified = Boolean.TRUE.equals(verifiedObj);

        try {
            User user = authService.processOAuth2GoogleLogin(sub, email, name, picture, emailVerified);
            String token = authService.issueSessionToken(user);
            response.addHeader(HttpHeaders.SET_COOKIE, jwtService.buildSessionCookie(token).toString());
            response.sendRedirect(frontendBase + "/");
        } catch (AuctionException ex) {
            redirectWithError(response, frontendBase, ex.getMessage());
        }
    }

    private void redirectWithError(HttpServletResponse response, String frontendBase, String message) throws IOException {
        String encoded = URLEncoder.encode(message != null ? message : "Google sign-in failed.", StandardCharsets.UTF_8);
        response.sendRedirect(frontendBase + "/#/login?oauthError=" + encoded);
    }

    private String normalizeFrontendBase() {
        String base = appProperties.getFrontendUrl();
        if (base == null || base.isBlank()) {
            return "http://localhost:5173";
        }
        return base.replaceAll("/+$", "");
    }
}
