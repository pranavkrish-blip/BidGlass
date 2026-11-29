package com.bidglass.dto;

import com.bidglass.constants.AuctionConstants;
import com.bidglass.domain.User;
import com.bidglass.domain.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Authentication request and response records.
 * // CONCEPT [P1: static & final] — Java records produce immutable classes with final fields
 */
public final class AuthDtos {

    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank(message = "Name is required")
            String name,

            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email,

            @NotBlank(message = "Password is required")
            @Size(min = AuctionConstants.MIN_PASSWORD_LENGTH, message = "Password must be at least 8 characters")
            String password
    ) {}

    public record LoginRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email,

            @NotBlank(message = "Password is required")
            String password
    ) {}

    public record GoogleLoginRequest(
            @NotBlank(message = "Google credential token is required")
            String credential
    ) {}

    public record UserResponse(
            Long id,
            String name,
            String email,
            Role role,
            String avatarUrl
    ) {
        public static UserResponse from(User user) {
            return new UserResponse(
                    user.getId(),
                    user.getName(),
                    user.getEmail(),
                    user.getRole(),
                    user.getAvatarUrl()
            );
        }
    }
}
