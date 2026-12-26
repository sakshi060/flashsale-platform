package com.sakshi.flashsale.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.sakshi.flashsale.TestUsers;
import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.security.RefreshTokens;

// Real Postgres: the bulk delete, and ShedLock's lock row in the shedlock table
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SessionCleanupIntegrationTest {

    @Autowired
    private SessionService sessionService;

    @Autowired
    private SessionCleanupJob sessionCleanupJob;

    @Autowired
    private SessionRepository sessionRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void cleanup_deletesOnlyExpiredSessions() {
        UserEntity user = newUser();
        Long expiredId = saveSession(user, Instant.now().minus(Duration.ofHours(1)));
        Long validId = saveSession(user, Instant.now().plus(Duration.ofDays(7)));

        sessionService.deleteExpiredSessions();

        assertThat(sessionRepository.findById(expiredId)).isEmpty();
        assertThat(sessionRepository.findById(validId)).isPresent();
    }

    @Test
    void job_runsOnce_thenTheLockSkipsAnImmediateSecondRun() {
        UserEntity user = newUser();
        Long first = saveSession(user, Instant.now().minus(Duration.ofHours(1)));

        sessionCleanupJob.deleteExpiredSessions();               // takes the lock, deletes
        assertThat(sessionRepository.findById(first)).isEmpty();

        Long second = saveSession(user, Instant.now().minus(Duration.ofHours(1)));
        sessionCleanupJob.deleteExpiredSessions();               // lockAtLeastFor = 1 minute: skipped

        // Proof the second run never happened: the new expired row is still there
        assertThat(sessionRepository.findById(second)).isPresent();
    }

    private UserEntity newUser() {
        return userRepository.findById(TestUsers.create(userRepository)).orElseThrow();
    }

    private Long saveSession(UserEntity user, Instant expiresAt) {
        Instant now = Instant.now();
        SessionEntity session = new SessionEntity(null, user, RefreshTokens.hash(UUID.randomUUID().toString()),
                now, now, expiresAt);
        return sessionRepository.save(session).getId();
    }
}