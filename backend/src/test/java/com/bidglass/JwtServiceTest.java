package com.bidglass;

import com.bidglass.config.AppProperties;
import com.bidglass.security.JwtService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    @Test
    void sessionAndLogoutCookiesFollowSecureCookieSetting() {
        AppProperties properties = new AppProperties();
        properties.getJwt().setSecret("unit-test-secret-with-at-least-32-characters");
        JwtService service = new JwtService(properties);

        assertFalse(service.buildSessionCookie("token").isSecure());
        assertFalse(service.clearSessionCookie().isSecure());

        properties.getJwt().setSecureCookie(true);
        service = new JwtService(properties);

        assertTrue(service.buildSessionCookie("token").isSecure());
        assertTrue(service.clearSessionCookie().isSecure());
    }
}
