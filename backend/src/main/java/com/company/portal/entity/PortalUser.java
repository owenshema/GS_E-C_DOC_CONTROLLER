package com.company.portal.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "portal_users")
public class PortalUser {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** An email address, except for accounts created before email usernames were introduced. */
    @Column(nullable = false, length = 254)
    private String username;

    @Column(name = "display_name", nullable = false, length = 80)
    private String displayName;

    @Column(length = 254)
    private String email;

    @Column(name = "preferred_language", nullable = false, length = 5)
    private String preferredLanguage;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_role", nullable = false, length = 16)
    private PortalUserRole role;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "password_changed_at", nullable = false)
    private Instant passwordChangedAt;

    /** Hash of the invitation link's code, or null once the user has created a password. */
    @Column(name = "invite_token_hash", length = 64, unique = true)
    private String inviteTokenHash;

    @Column(name = "invite_expires_at")
    private Instant inviteExpiresAt;

    protected PortalUser() {
    }

    public PortalUser(String username, String displayName, String passwordHash, PortalUserRole role) {
        this.username = username;
        this.displayName = displayName;
        this.email = username.contains("@") ? username : null;
        this.preferredLanguage = "en";
        this.passwordHash = passwordHash;
        this.role = role;
        this.enabled = true;
        this.createdAt = Instant.now();
        this.passwordChangedAt = this.createdAt;
    }

    public void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.passwordChangedAt = Instant.now();
        this.inviteTokenHash = null;
        this.inviteExpiresAt = null;
    }

    public void invite(String tokenHash, Instant expiresAt) {
        this.inviteTokenHash = tokenHash;
        this.inviteExpiresAt = expiresAt;
    }

    public boolean isInvitePending() {
        return inviteTokenHash != null;
    }

    public boolean canAcceptInvite() {
        return enabled && inviteExpiresAt != null && Instant.now().isBefore(inviteExpiresAt);
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void switchToEmailUsername(String email) {
        this.username = email;
        this.email = email;
    }

    public void updateProfile(String displayName, String preferredLanguage) {
        this.displayName = displayName;
        this.preferredLanguage = preferredLanguage;
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getEmail() {
        return email;
    }

    public String getPreferredLanguage() {
        return preferredLanguage;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public PortalUserRole getRole() {
        return role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getInviteTokenHash() {
        return inviteTokenHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }
}
