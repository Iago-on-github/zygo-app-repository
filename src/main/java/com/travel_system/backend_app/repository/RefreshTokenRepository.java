package com.travel_system.backend_app.repository;

import com.travel_system.backend_app.model.RefreshToken;
import com.travel_system.backend_app.model.enums.TokenRevokedReason;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RefreshToken r WHERE r.id = :id")
    Optional<RefreshToken> findByIdForUpdate(@Param("id") UUID id);

    @Modifying
    @Query("UPDATE RefreshToken r SET r.revokedAt = :now, r.tokenRevokedReason = :reason WHERE r.familyId = :familyId AND r.revokedAt IS NULL")
    int revokeFamily(UUID familyId, TokenRevokedReason reason, Instant now);

    @Modifying
    @Query("UPDATE RefreshToken r SET r.revokedAt = :now, r.tokenRevokedReason = :reason WHERE r.userAccountId = :userAccountId AND r.revokedAt IS NULL")
    int revokeAllActiveByUser(UUID userAccountId, TokenRevokedReason reason, Instant now);

    @Modifying
    @Query("UPDATE RefreshToken r SET r.revokedAt = :now, r.tokenRevokedReason = :reason WHERE r.userAccountId IN :userIds AND r.revokedAt IS NULL")
    int revokeAllActiveByUsers(List<UUID> userIds, TokenRevokedReason reason, Instant now);

    @Modifying
    @Query("DELETE FROM RefreshToken r WHERE r.expiresAt < :now")
    int deleteExpired(Instant now);

    boolean existsByFamilyIdAndRevokedAtIsNull(UUID familyId);
}
