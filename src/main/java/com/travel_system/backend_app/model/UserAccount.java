package com.travel_system.backend_app.model;

import com.travel_system.backend_app.model.enums.InactivityStage;
import com.travel_system.backend_app.model.enums.UserAccountType;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Entity
@Table(name = "user_account_table",
        uniqueConstraints = @UniqueConstraint(name = "uk_user_account_email", columnNames = "email"))
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(unique = true)
    private String email;
    @Column(nullable = false)
    private String password;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserAccountType userAccountType;
    private boolean emailVerified = false;
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "user_account_permissions", joinColumns = {@JoinColumn (name="id_account_id")},
    inverseJoinColumns = {@JoinColumn (name = "permission_id")})
    private Set<Permissions> permissions = new HashSet<>();
    @OneToMany(mappedBy = "userAccount", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<PushNotificationDeviceToken> PushNotificationDeviceTokens = new HashSet<>();
    @Enumerated(EnumType.STRING)
    private InactivityStage inactivityStage;
    private Instant emailVerifiedAt;
    private LocalDate termsAcceptedAt;
    private Instant lastActivityAt;
    private Instant inactiveAt;
    private Instant passwordChangedAt;

    private Instant inactivityStageAt;
    private Instant anonymizedAt;
    private Instant firstJoinedCustomerAt;

    public UserAccount() {
    }

    public UserAccount(UUID id, String email, String password, UserAccountType userAccountType, boolean emailVerified, InactivityStage inactivityStage, Instant emailVerifiedAt, LocalDate termsAcceptedAt, Instant lastActivityAt, Instant inactiveAt, Instant passwordChangedAt, Instant inactivityStageAt, Instant anonymizedAt, Instant firstJoinedCustomerAt) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.userAccountType = userAccountType;
        this.emailVerified = emailVerified;
        this.inactivityStage = inactivityStage;
        this.emailVerifiedAt = emailVerifiedAt;
        this.termsAcceptedAt = termsAcceptedAt;
        this.lastActivityAt = lastActivityAt;
        this.inactiveAt = inactiveAt;
        this.passwordChangedAt = passwordChangedAt;
        this.inactivityStageAt = inactivityStageAt;
        this.anonymizedAt = anonymizedAt;
        this.firstJoinedCustomerAt = firstJoinedCustomerAt;
    }

    public List<String> getRoles() {
        List<String> roles = new ArrayList<>();
        for (Permissions permission : permissions) {
            roles.add(permission.getDescription());
        }
        return roles;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public UserAccountType getUserAccountType() {
        return userAccountType;
    }

    public void setUserAccountType(UserAccountType userAccountType) {
        this.userAccountType = userAccountType;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public Set<Permissions> getPermissions() {
        return permissions;
    }

    public void setPermissions(Set<Permissions> permissions) {
        this.permissions = permissions;
    }

    public Set<PushNotificationDeviceToken> getPushNotificationDeviceTokens() {
        return PushNotificationDeviceTokens;
    }

    public void setPushNotificationDeviceTokens(Set<PushNotificationDeviceToken> pushNotificationDeviceTokens) {
        PushNotificationDeviceTokens = pushNotificationDeviceTokens;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public void setEmailVerifiedAt(Instant emailVerifiedAt) {
        this.emailVerifiedAt = emailVerifiedAt;
    }

    public LocalDate getTermsAcceptedAt() {
        return termsAcceptedAt;
    }

    public void setTermsAcceptedAt(LocalDate termsAcceptedAt) {
        this.termsAcceptedAt = termsAcceptedAt;
    }

    public Instant getLastActivityAt() {
        return lastActivityAt;
    }

    public void setLastActivityAt(Instant lastActivityAt) {
        this.lastActivityAt = lastActivityAt;
    }

    public Instant getInactiveAt() {
        return inactiveAt;
    }

    public void setInactiveAt(Instant inactiveAt) {
        this.inactiveAt = inactiveAt;
    }

    public InactivityStage getInactivityStage() {
        return inactivityStage;
    }

    public void setInactivityStage(InactivityStage inactivityStage) {
        this.inactivityStage = inactivityStage;
    }

    public Instant getPasswordChanged() {
        return passwordChangedAt;
    }

    public void setPasswordChanged(Instant passwordChangedAt) {
        this.passwordChangedAt = passwordChangedAt;
    }

    public InactivityStage getInactivityState() {
        return inactivityStage;
    }

    public void setInactivityState(InactivityStage inactivityStage) {
        this.inactivityStage = inactivityStage;
    }

    public Instant getInactivityStageAt() {
        return inactivityStageAt;
    }

    public void setInactivityStageAt(Instant inactivityStageAt) {
        this.inactivityStageAt = inactivityStageAt;
    }

    public Instant getAnonymizedAt() {
        return anonymizedAt;
    }

    public void setAnonymizedAt(Instant anonymizedAt) {
        this.anonymizedAt = anonymizedAt;
    }

    public Instant getFirstJoinedCustomerAt() {
        return firstJoinedCustomerAt;
    }

    public void setFirstJoinedCustomerAt(Instant firstJoinedCustomerAt) {
        this.firstJoinedCustomerAt = firstJoinedCustomerAt;
    }
}


/*
 * entidade global de autenticação, responde a pergunta de "quem está tentando se autenticar?"
 * */