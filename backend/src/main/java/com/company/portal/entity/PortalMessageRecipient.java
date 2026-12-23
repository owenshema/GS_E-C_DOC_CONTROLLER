package com.company.portal.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "portal_message_recipients")
public class PortalMessageRecipient {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false)
    private PortalMessage message;

    /** Null when the address does not belong to a portal account. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private PortalUser user;

    @Column(nullable = false, length = 254)
    private String address;

    @Column(name = "read_at")
    private Instant readAt;

    protected PortalMessageRecipient() {
    }

    PortalMessageRecipient(PortalMessage message, PortalUser user, String address) {
        this.message = message;
        this.user = user;
        this.address = address;
    }

    public void markRead() {
        if (readAt == null) {
            readAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public PortalMessage getMessage() {
        return message;
    }

    public PortalUser getUser() {
        return user;
    }

    public String getAddress() {
        return address;
    }

    public Instant getReadAt() {
        return readAt;
    }
}
