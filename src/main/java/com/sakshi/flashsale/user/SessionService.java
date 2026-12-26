package com.sakshi.flashsale.user;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakshi.flashsale.aspect.SensitiveArgs;
import com.sakshi.flashsale.security.InvalidRefreshTokenException;
import com.sakshi.flashsale.security.RefreshTokens;
import com.sakshi.flashsale.security.SessionProperties;

@SensitiveArgs
@Service
public class SessionService {

    private final SessionRepository sessionRepository;
    private final SessionProperties properties;

    public SessionService(SessionRepository sessionRepository, SessionProperties properties) {
        this.sessionRepository = sessionRepository;
        this.properties = properties;
    }

    // Starts a session and returns the raw refresh token; only its hash is stored
    @Transactional
    public String createSession(UserEntity user) {
        List<SessionEntity> sessions = sessionRepository.findByUserIdOrderByLastUsedAtAsc(user.getId());
        int excess = sessions.size() - properties.maxPerUser() + 1;
        if (excess > 0) {
            sessionRepository.deleteAll(sessions.subList(0, excess));    // log out the oldest devices
        }

        String rawToken = RefreshTokens.generate();
        Instant now = Instant.now();
        sessionRepository.save(new SessionEntity(null, user, RefreshTokens.hash(rawToken),
                now, now, now.plus(properties.refreshTokenTtl())));
        return rawToken;
    }

    // Swaps the refresh token for a new one; the old one stops working immediately
    @Transactional
    public RotatedSession rotate(String rawToken) {
        String newRawToken = RefreshTokens.generate();
        String newHash = RefreshTokens.hash(newRawToken);

        int updatedRows = sessionRepository.rotate(RefreshTokens.hash(rawToken), newHash, Instant.now());
        if (updatedRows == 0) {
            throw new InvalidRefreshTokenException();      // unknown, already used, or expired
        }

        SessionEntity session = sessionRepository.findByRefreshTokenHash(newHash).orElseThrow();
        return new RotatedSession(session.getUser(), newRawToken);
    }

    @Transactional
    public void deleteSession(String rawToken) {
        sessionRepository.deleteByRefreshTokenHash(RefreshTokens.hash(rawToken));
    }

    // Safe to run any number of times: a second run finds nothing left to delete
    @Transactional
    public int deleteExpiredSessions() {
        return sessionRepository.deleteExpired(Instant.now());
    }

    @Transactional
    public void deleteAllSessions(Long userId) {
        sessionRepository.deleteByUserId(userId);
    }
}