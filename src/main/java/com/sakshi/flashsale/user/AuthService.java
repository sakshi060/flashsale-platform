package com.sakshi.flashsale.user;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import com.sakshi.flashsale.aspect.SensitiveArgs;
import com.sakshi.flashsale.security.InvalidRefreshTokenException;
import com.sakshi.flashsale.security.JwtTokenProvider;

@SensitiveArgs
@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final SessionService sessionService;

    public AuthService(AuthenticationManager authenticationManager, JwtTokenProvider jwtTokenProvider,
                       SessionService sessionService) {
        this.authenticationManager = authenticationManager;
        this.jwtTokenProvider = jwtTokenProvider;
        this.sessionService = sessionService;
    }

    // Checks email and BCrypt password once; throws BadCredentialsException if wrong
    public AuthTokens login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));
        UserEntity user = (UserEntity) authentication.getPrincipal();

        String refreshToken = sessionService.createSession(user);
        return new AuthTokens(jwtTokenProvider.generateAccessToken(user), refreshToken);
    }

    // No password: the refresh token proves who you are; the user is reloaded so role changes apply
    public AuthTokens refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new InvalidRefreshTokenException();
        }
        RotatedSession rotated = sessionService.rotate(refreshToken);
        return new AuthTokens(jwtTokenProvider.generateAccessToken(rotated.user()), rotated.refreshToken());
    }

    // Logging out twice, or without a cookie, is fine: nothing to delete
    public void logout(String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            sessionService.deleteSession(refreshToken);
        }
    }

    public void logoutEverywhere(UserEntity user) {
        sessionService.deleteAllSessions(user.getId());
    }
}