package com.bidglass.security;

import com.bidglass.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Stores the short-lived OAuth2 authorization request (state, nonce, redirectUri)
 * in a signed HttpOnly SameSite=Lax cookie so the backend remains stateless without JSESSIONID.
 */
@Component
public class HttpCookieOAuth2AuthorizationRequestRepository implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    public static final String OAUTH2_AUTH_REQUEST_COOKIE_NAME = "bg_oauth2_req";
    private static final int COOKIE_EXPIRE_SECONDS = 180;

    private final boolean secureCookie;
    private final SecretKey signingKey;

    public HttpCookieOAuth2AuthorizationRequestRepository(AppProperties appProperties) {
        this.secureCookie = appProperties.getJwt().isSecureCookie();
        String secret = appProperties.getJwt().getSecret();
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("app.jwt.secret must contain at least 32 characters.");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        String token = extractCookie(request);
        if (token == null || token.isBlank()) {
            return null;
        }
        return deserialize(token);
    }

    @Override
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest authorizationRequest,
                                         HttpServletRequest request,
                                         HttpServletResponse response) {
        if (authorizationRequest == null) {
            clearCookie(response);
            return;
        }
        String signed = serialize(authorizationRequest);
        ResponseCookie cookie = ResponseCookie.from(OAUTH2_AUTH_REQUEST_COOKIE_NAME, signed)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/")
                .maxAge(COOKIE_EXPIRE_SECONDS)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request,
                                                                 HttpServletResponse response) {
        OAuth2AuthorizationRequest existing = loadAuthorizationRequest(request);
        clearCookie(response);
        return existing;
    }

    public void clearCookie(HttpServletResponse response) {
        ResponseCookie cleared = ResponseCookie.from(OAUTH2_AUTH_REQUEST_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cleared.toString());
    }

    private String serialize(OAuth2AuthorizationRequest req) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .issuedAt(new Date(now))
                .expiration(new Date(now + COOKIE_EXPIRE_SECONDS * 1000L))
                .claim("authorizationUri", req.getAuthorizationUri())
                .claim("clientId", req.getClientId())
                .claim("redirectUri", req.getRedirectUri())
                .claim("scopes", new ArrayList<>(req.getScopes()))
                .claim("state", req.getState())
                .claim("authorizationRequestUri", req.getAuthorizationRequestUri())
                .claim("additionalParameters", req.getAdditionalParameters())
                .claim("attributes", req.getAttributes())
                .signWith(signingKey)
                .compact();
    }

    @SuppressWarnings("unchecked")
    private OAuth2AuthorizationRequest deserialize(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            List<String> scopesList = claims.get("scopes", List.class);
            Set<String> scopes = scopesList != null ? new LinkedHashSet<>(scopesList) : Set.of();
            Map<String, Object> additionalParameters = claims.get("additionalParameters", Map.class);
            Map<String, Object> attributes = claims.get("attributes", Map.class);

            return OAuth2AuthorizationRequest.authorizationCode()
                    .authorizationUri(claims.get("authorizationUri", String.class))
                    .clientId(claims.get("clientId", String.class))
                    .redirectUri(claims.get("redirectUri", String.class))
                    .scopes(scopes)
                    .state(claims.get("state", String.class))
                    .authorizationRequestUri(claims.get("authorizationRequestUri", String.class))
                    .additionalParameters(additionalParameters != null ? additionalParameters : Map.of())
                    .attributes(attributes != null ? attributes : Map.of())
                    .build();
        } catch (JwtException | IllegalArgumentException ex) {
            return null;
        }
    }

    private String extractCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (OAUTH2_AUTH_REQUEST_COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
