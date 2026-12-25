package com.sakshi.flashsale.user;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sakshi.flashsale.security.JwtTokenProvider;
import com.sakshi.flashsale.security.SessionProperties;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(path = "/api/v1/auth")
@Tag(name = "Auth", description = "Signup, login, refresh and logout")
public class AuthController {

    private static final String REFRESH_COOKIE = "refresh_token";

    private final UserService userService;
    private final AuthService authService;
    private final JwtTokenProvider jwtTokenProvider;
    private final SessionProperties sessionProperties;

    public AuthController(UserService userService, AuthService authService,
                          JwtTokenProvider jwtTokenProvider, SessionProperties sessionProperties) {
        this.userService = userService;
        this.authService = authService;
        this.jwtTokenProvider = jwtTokenProvider;
        this.sessionProperties = sessionProperties;
    }

    @PostMapping(path = "/signup")
    public ResponseEntity<UserDTO> signup(@RequestBody @Valid SignupRequest request) {
        return new ResponseEntity<>(userService.signup(request), HttpStatus.CREATED);
    }

    @PostMapping(path = "/login")
    public ResponseEntity<LoginResponse> login(@RequestBody @Valid LoginRequest request) {
        return withTokens(authService.login(request));
    }

    // The browser sends the cookie by itself; no access token needed (it may have expired)
    @PostMapping(path = "/refresh")
    public ResponseEntity<LoginResponse> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        return withTokens(authService.refresh(refreshToken));
    }

    @PostMapping(path = "/logout")
    public ResponseEntity<Boolean> logout(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        authService.logout(refreshToken);
        return clearCookie();
    }

    // Needs a valid access token: ends every session of this user, on every device
    @PostMapping(path = "/logout-all")
    public ResponseEntity<Boolean> logoutEverywhere(@AuthenticationPrincipal UserEntity currentUser) {
        authService.logoutEverywhere(currentUser);
        return clearCookie();
    }

    private ResponseEntity<LoginResponse> withTokens(AuthTokens tokens) {
        LoginResponse body = new LoginResponse(tokens.accessToken(), "Bearer",
                jwtTokenProvider.getAccessTokenTtl().toSeconds());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        refreshCookie(tokens.refreshToken(), sessionProperties.refreshTokenTtl()).toString())
                .body(body);
    }

    private ResponseEntity<Boolean> clearCookie() {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())   // Max-Age=0 deletes it
                .body(true);
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)                                // JavaScript can't read it, so XSS can't steal it
                .secure(sessionProperties.cookieSecure())       // HTTPS only in production
                .sameSite("Strict")                             // not sent on requests started by other sites
                .path("/api/v1/auth")                           // sent only to the auth endpoints
                .maxAge(maxAge)
                .build();
    }
}