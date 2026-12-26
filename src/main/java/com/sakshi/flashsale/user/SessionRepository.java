package com.sakshi.flashsale.user;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface SessionRepository extends JpaRepository<SessionEntity, Long> {

    @EntityGraph(attributePaths = "user")
    Optional<SessionEntity> findByRefreshTokenHash(String refreshTokenHash);

    // Oldest first, so the session limit can drop the least recently used device
    List<SessionEntity> findByUserIdOrderByLastUsedAtAsc(Long userId);

    // Rotation in one statement: of two parallel refreshes with the same token, only one wins
    @Modifying
    @Query("update SessionEntity s set s.refreshTokenHash = :newHash, s.lastUsedAt = :now "
            + "where s.refreshTokenHash = :oldHash and s.expiresAt > :now")
    int rotate(@Param("oldHash") String oldHash, @Param("newHash") String newHash, @Param("now") Instant now);

    // One bulk DELETE; the derived deleteBy... would load every row and delete them one by one
    @Modifying
    @Query("delete from SessionEntity s where s.expiresAt < :now")
    int deleteExpired(@Param("now") Instant now);

    long deleteByRefreshTokenHash(String refreshTokenHash);

    long deleteByUserId(Long userId);
}