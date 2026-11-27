package com.travel_system.backend_app.model;

/*
* auditoria para remoção automática de contas inativas pelo sistema
* usado para contas em anonymized (anonimizadas) e em removal (removidas)
* */

import com.travel_system.backend_app.model.enums.AuditAction;
import com.travel_system.backend_app.model.enums.AuditReason;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "account_removal_audit_table")
public class AccountRemovalAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(nullable = false)
    private UUID userAccountId;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private AuditAction action;
    @Column(name = "audit_reason", nullable = false)
    @Enumerated(EnumType.STRING)
    private AuditReason reason;
    @Column(nullable = false)
    private Instant executedAt;

    public AccountRemovalAudit() {
    }

    public AccountRemovalAudit(UUID id, UUID userAccountId, AuditAction action, AuditReason reason, Instant executedAt) {
        this.id = id;
        this.userAccountId = userAccountId;
        this.action = action;
        this.reason = reason;
        this.executedAt = executedAt;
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

    public AuditAction getAction() {
        return action;
    }

    public void setAction(AuditAction action) {
        this.action = action;
    }

    public AuditReason getReason() {
        return reason;
    }

    public void setReason(AuditReason reason) {
        this.reason = reason;
    }

    public Instant getExecutedAt() {
        return executedAt;
    }

    public void setExecutedAt(Instant executedAt) {
        this.executedAt = executedAt;
    }
}

