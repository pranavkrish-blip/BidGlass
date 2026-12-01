package com.bidglass.service;

import com.bidglass.config.AppProperties;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.Role;
import com.bidglass.dto.AuthDtos.*;
import com.bidglass.exception.AuctionException;
import com.bidglass.repository.UserRepository;
import com.bidglass.security.GoogleTokenVerifier;
import com.bidglass.security.JwtService;
import com.bidglass.util.AuditLogFormatter;
import com.bidglass.util.Metrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles registration, email/password login, Google ID-token sign-in, and login rate-limiting.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int MAX_LOGIN_ATTEMPTS = 10;
    private static final long LOCK_WINDOW_SECONDS = 300;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final GoogleTokenVerifier googleTokenVerifier;
    private final AppProperties appProperties;

    // Simple in-memory login rate guard keyed by normalized email
    private final ConcurrentHashMap<String, AttemptWindow> loginAttempts = new ConcurrentHashMap<>();

    private record AttemptWindow(int count, Instant windowStart) {}

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       GoogleTokenVerifier googleTokenVerifier,
                       AppProperties appProperties) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.googleTokenVerifier = googleTokenVerifier;
        this.appProperties = appProperties;
    }

    @Transactional
    public User register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        String registrationKey = "register:" + email;
        checkRateLimit(registrationKey, "Too many registration attempts. Please wait a few minutes and try again.");
        recordAttempt(registrationKey);
        if (userRepository.existsByEmail(email)) {
            throw new AuctionException("VALIDATION_ERROR", "An account with this email already exists.");
        }

        if (isAdminEmail(email)) {
            throw new AuctionException("FORBIDDEN", "Configured admin accounts must be provisioned out of band.");
        }
        User user = new User(req.name().trim(), email, passwordEncoder.encode(req.password()), Role.USER);
        User saved = userRepository.save(user);

        Metrics.incrementRegistrations();
        log.info(AuditLogFormatter.formatAuthEvent("REGISTER", email, "OK"));
        return saved;
    }

    public User login(LoginRequest req) {
        String email = req.email().trim().toLowerCase();
        checkRateLimit(email, "Too many failed login attempts. Please wait a few minutes and try again.");

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> {
                    recordAttempt(email);
                    return new AuctionException("UNAUTHENTICATED", "Incorrect email or password.");
                });

        if (user.getPasswordHash() == null || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            recordAttempt(email);
            log.warn(AuditLogFormatter.formatAuthEvent("LOGIN", email, "FAILED"));
            throw new AuctionException("UNAUTHENTICATED", "Incorrect email or password.");
        }

        loginAttempts.remove(email);
        Metrics.incrementLogins();
        log.info(AuditLogFormatter.formatAuthEvent("LOGIN", email, "OK"));
        return user;
    }

    @Transactional
    public User googleLogin(GoogleLoginRequest req) {
        var verified = googleTokenVerifier.verify(req.credential());
        if (!verified.emailVerified()) {
            throw new AuctionException("UNAUTHENTICATED", "Your Google email address must be verified before signing in.");
        }
        String email = verified.email();
        if (isAdminEmail(email)) {
            throw new AuctionException("FORBIDDEN", "Admin accounts must sign in using email and password.");
        }

        User user = userRepository.findByGoogleSub(verified.sub())
                .or(() -> userRepository.findByEmail(email))
                .orElseGet(() -> {
                    User newUser = new User(verified.name(), email, null, Role.USER);
                    newUser.setGoogleSub(verified.sub());
                    newUser.setAvatarUrl(verified.picture());
                    Metrics.incrementRegistrations();
                    return newUser;
                });

        if (user.getRole() == Role.ADMIN) {
            throw new AuctionException("FORBIDDEN", "Admin accounts must sign in using email and password.");
        }

        if (user.getGoogleSub() == null) {
            user.setGoogleSub(verified.sub());
        }
        if (user.getAvatarUrl() == null && verified.picture() != null) {
            user.setAvatarUrl(verified.picture());
        }
        User saved = userRepository.save(user);
        Metrics.incrementLogins();
        log.info(AuditLogFormatter.formatAuthEvent("GOOGLE_LOGIN", email, "OK"));
        return saved;
    }

    /**
     * Locates or creates a BidGlass USER for a Google OAuth2 / OIDC login.
     * Uses Google's stable subject identifier (sub) first, links existing USER accounts
     * only when email is verified, and never automatically grants ADMIN privileges.
     */
    @Transactional
    public User processOAuth2GoogleLogin(String sub, String rawEmail, String name, String avatarUrl, boolean emailVerified) {
        if (sub == null || sub.isBlank()) {
            throw new AuctionException("UNAUTHENTICATED", "Google account did not return a subject identifier.");
        }
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new AuctionException("UNAUTHENTICATED", "Google account did not provide an email address.");
        }

        String normalizedEmail = rawEmail.trim().toLowerCase();
        String displayName = (name != null && !name.isBlank()) ? name.trim() : normalizedEmail.split("@")[0];

        User user = userRepository.findByGoogleSub(sub).orElse(null);

        if (user == null) {
            if (!emailVerified) {
                throw new AuctionException("UNAUTHENTICATED", "Your Google email address must be verified before signing in.");
            }
            User existingByEmail = userRepository.findByEmail(normalizedEmail).orElse(null);
            if (existingByEmail != null) {
                if (existingByEmail.getRole() == Role.ADMIN) {
                    throw new AuctionException("FORBIDDEN", "Admin accounts must sign in using email and password.");
                }
                if (existingByEmail.getGoogleSub() != null && !sub.equals(existingByEmail.getGoogleSub())) {
                    throw new AuctionException("CONFLICT", "This email is already linked to a different Google account.");
                }
                existingByEmail.setGoogleSub(sub);
                if (existingByEmail.getAvatarUrl() == null && avatarUrl != null && !avatarUrl.isBlank()) {
                    existingByEmail.setAvatarUrl(avatarUrl);
                }
                user = existingByEmail;
            } else {
                user = new User(displayName, normalizedEmail, null, Role.USER);
                user.setGoogleSub(sub);
                if (avatarUrl != null && !avatarUrl.isBlank()) {
                    user.setAvatarUrl(avatarUrl);
                }
                Metrics.incrementRegistrations();
            }
        } else {
            if (user.getRole() == Role.ADMIN) {
                throw new AuctionException("FORBIDDEN", "Admin accounts must sign in using email and password.");
            }
            if (!normalizedEmail.equals(user.getEmail()) && emailVerified && !userRepository.existsByEmail(normalizedEmail)) {
                user.setEmail(normalizedEmail);
            }
            if (avatarUrl != null && !avatarUrl.isBlank() && user.getAvatarUrl() == null) {
                user.setAvatarUrl(avatarUrl);
            }
        }

        User saved = userRepository.save(user);
        Metrics.incrementLogins();
        log.info(AuditLogFormatter.formatAuthEvent("GOOGLE_OAUTH2_LOGIN", saved.getEmail(), "OK"));
        return saved;
    }

    public String issueSessionToken(User user) {
        return jwtService.generateToken(user);
    }

    private boolean isAdminEmail(String email) {
        return appProperties.getAdmin().getEmailList().contains(email.toLowerCase());
    }

    private void checkRateLimit(String key, String limitMessage) {
        AttemptWindow window = loginAttempts.get(key);
        if (window == null) return;
        if (Instant.now().isAfter(window.windowStart().plusSeconds(LOCK_WINDOW_SECONDS))) {
            loginAttempts.remove(key);
            return;
        }
        if (window.count() >= MAX_LOGIN_ATTEMPTS) {
            throw new AuctionException("FORBIDDEN", limitMessage);
        }
    }

    private void recordAttempt(String key) {
        Instant now = Instant.now();
        loginAttempts.compute(key, (k, existing) -> {
            if (existing == null || now.isAfter(existing.windowStart().plusSeconds(LOCK_WINDOW_SECONDS))) {
                return new AttemptWindow(1, now);
            }
            return new AttemptWindow(existing.count() + 1, existing.windowStart());
        });
    }
}
