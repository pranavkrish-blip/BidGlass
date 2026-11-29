package com.bidglass.config;

import com.bidglass.domain.User;
import com.bidglass.domain.enums.Role;
import com.bidglass.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Creates the first production administrator only when explicitly configured.
 * Remove INITIAL_ADMIN_PASSWORD from the host after the first successful startup.
 */
@Component
@Profile("prod")
@Order(1)
public class ProductionAdminBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ProductionAdminBootstrap.class);
    private static final int MIN_PASSWORD_LENGTH = 12;

    private final Environment environment;
    private final AppProperties appProperties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public ProductionAdminBootstrap(Environment environment,
                                    AppProperties appProperties,
                                    UserRepository userRepository,
                                    PasswordEncoder passwordEncoder) {
        this.environment = environment;
        this.appProperties = appProperties;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = environment.getProperty("INITIAL_ADMIN_EMAIL", "").trim().toLowerCase(Locale.ROOT);
        String password = environment.getProperty("INITIAL_ADMIN_PASSWORD", "");

        if (email.isBlank() && password.isBlank()) {
            return;
        }
        if (email.isBlank() || password.isBlank()) {
            throw new IllegalStateException("Set both INITIAL_ADMIN_EMAIL and INITIAL_ADMIN_PASSWORD for initial admin setup.");
        }
        if (!appProperties.getAdmin().getEmailList().contains(email)) {
            throw new IllegalStateException("INITIAL_ADMIN_EMAIL must also appear in ADMIN_EMAILS.");
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("INITIAL_ADMIN_PASSWORD must be at least 12 characters.");
        }

        User existing = userRepository.findByEmail(email).orElse(null);
        if (existing != null) {
            if (existing.getRole() != Role.ADMIN) {
                throw new IllegalStateException("Initial admin email already belongs to a non-admin account.");
            }
            return;
        }

        userRepository.save(new User("BidGlass Admin", email, passwordEncoder.encode(password), Role.ADMIN));
        log.info("Created the initial production admin account for {}", email);
    }
}
