package com.bidglass.web;

import com.bidglass.domain.User;
import com.bidglass.dto.AuthDtos.*;
import com.bidglass.security.JwtService;
import com.bidglass.service.AuthService;
import com.bidglass.util.ApiResponse;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Authentication endpoints: register, email login, Google ID-token login, logout, current session.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final JwtService jwtService;

    public AuthController(AuthService authService, JwtService jwtService) {
        this.authService = authService;
        this.jwtService = jwtService;
    }

    @PostMapping("/register")
    @Operation(responses = {@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Account created")})
    public ResponseEntity<ApiResponse<UserResponse>> register(@Valid @RequestBody RegisterRequest req) {
        User user = authService.register(req);
        String token = authService.issueSessionToken(user);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, jwtService.buildSessionCookie(token).toString())
                .body(ApiResponse.ok(UserResponse.from(user), "Account created."));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<UserResponse>> login(@Valid @RequestBody LoginRequest req) {
        User user = authService.login(req);
        String token = authService.issueSessionToken(user);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, jwtService.buildSessionCookie(token).toString())
                .body(ApiResponse.ok(UserResponse.from(user), "Logged in."));
    }

    @PostMapping("/google")
    public ResponseEntity<ApiResponse<UserResponse>> googleLogin(@Valid @RequestBody GoogleLoginRequest req) {
        User user = authService.googleLogin(req);
        String token = authService.issueSessionToken(user);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, jwtService.buildSessionCookie(token).toString())
                .body(ApiResponse.ok(UserResponse.from(user), "Logged in with Google."));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout() {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, jwtService.clearSessionCookie().toString())
                .body(ApiResponse.ok(null, "Logged out."));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> me(@AuthenticationPrincipal User user) {
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(ApiResponse.ok(UserResponse.from(user)));
    }
}
