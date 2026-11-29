package com.bidglass.security;

import com.bidglass.config.AppProperties;
import com.bidglass.exception.AuctionException;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;

/**
 * Verifies Google Sign-In ID tokens against Google's public keys and GOOGLE_CLIENT_ID.
 * No client secret is needed for the ID-token flow.
 */
@Component
public class GoogleTokenVerifier {

    private final AppProperties appProperties;

    public record VerifiedGoogleUser(String sub, String email, String name, String picture, boolean emailVerified) {}

    public GoogleTokenVerifier(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    public VerifiedGoogleUser verify(String idTokenString) {
        String clientId = appProperties.getGoogle().getClientId();
        if (clientId == null || clientId.isBlank()) {
            throw new AuctionException("VALIDATION_ERROR", "Google sign-in is not configured on this server.");
        }

        try {
            GoogleIdTokenVerifier verifier = new GoogleIdTokenVerifier.Builder(
                    new NetHttpTransport(), GsonFactory.getDefaultInstance())
                    .setAudience(Collections.singletonList(clientId))
                    .build();

            GoogleIdToken idToken = verifier.verify(idTokenString);
            if (idToken == null) {
                throw new AuctionException("UNAUTHENTICATED", "Invalid or expired Google ID token.");
            }

            GoogleIdToken.Payload payload = idToken.getPayload();
            String sub = payload.getSubject();
            String email = payload.getEmail();
            boolean emailVerified = Boolean.TRUE.equals(payload.get("email_verified"));
            String name = (String) payload.get("name");
            String picture = (String) payload.get("picture");

            if (email == null || email.isBlank()) {
                throw new AuctionException("UNAUTHENTICATED", "Google account did not provide an email address.");
            }
            if (name == null || name.isBlank()) {
                name = email.substring(0, email.indexOf('@'));
            }

            return new VerifiedGoogleUser(sub, email.toLowerCase(), name, picture, emailVerified);
        } catch (AuctionException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AuctionException("UNAUTHENTICATED", "Could not verify Google token. Please try again.", ex);
        }
    }
}
