package com.travel_system.backend_app.model;

import com.travel_system.backend_app.model.enums.TokenRevokedReason;
import jakarta.persistence.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refresh_token_table")
@EntityListeners(AuditingEntityListener.class)
public class RefreshToken {

    /*
    * o id não possui gerador próprio pois é um jti
    * jti = identificador único do próprio token, usado para impedir reuso ou revogação individual
    * */

    @Id
    private UUID id;
    @Column(nullable = false)
    private UUID userAccountId;
    @Column(nullable = false)
    private UUID familyId; // id da session (sid)
    private UUID replacedById;

    @Column(nullable = false)
    private Instant expiresAt;
    @Column(nullable = false)
    private Instant sessionExpiresAt;
    @CreatedDate
    private Instant createdAt;
    private Instant usedAt;

    @Enumerated(EnumType.STRING)
    private TokenRevokedReason tokenRevokedReason;
    private Instant revokedAt;

    public RefreshToken() {
    }

    public RefreshToken(UUID id, UUID userAccountId, UUID familyId, UUID replacedById, Instant expiresAt, Instant sessionExpiresAt, Instant createdAt, Instant usedAt, TokenRevokedReason tokenRevokedReason, Instant revokedAt) {
        this.id = id;
        this.userAccountId = userAccountId;
        this.familyId = familyId;
        this.replacedById = replacedById;
        this.expiresAt = expiresAt;
        this.sessionExpiresAt = sessionExpiresAt;
        this.createdAt = createdAt;
        this.usedAt = usedAt;
        this.tokenRevokedReason = tokenRevokedReason;
        this.revokedAt = revokedAt;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getUserAccountId() {
        return userAccountId;
    }

    public void setUserAccountId(UUID userAccountId) {
        this.userAccountId = userAccountId;
    }

    public UUID getFamilyId() {
        return familyId;
    }

    public void setFamilyId(UUID familyId) {
        this.familyId = familyId;
    }

    public UUID getReplacedById() {
        return replacedById;
    }

    public void setReplacedById(UUID replacedById) {
        this.replacedById = replacedById;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getSessionExpiresAt() {
        return sessionExpiresAt;
    }

    public void setSessionExpiresAt(Instant sessionExpiresAt) {
        this.sessionExpiresAt = sessionExpiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    public void setUsedAt(Instant usedAt) {
        this.usedAt = usedAt;
    }

    public TokenRevokedReason getTokenRevokedReason() {
        return tokenRevokedReason;
    }

    public void setTokenRevokedReason(TokenRevokedReason tokenRevokedReason) {
        this.tokenRevokedReason = tokenRevokedReason;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Instant revokedAt) {
        this.revokedAt = revokedAt;
    }
}
