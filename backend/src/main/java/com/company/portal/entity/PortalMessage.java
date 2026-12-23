package com.company.portal.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

@Entity
@Table(name = "portal_messages")
public class PortalMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false)
    private PortalUser sender;

    @Column(nullable = false, length = 200)
    private String subject;

    @Column(nullable = false, length = 10000)
    private String body;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "email_status", nullable = false, length = 16)
    private MessageEmailStatus emailStatus;

    @Column(name = "attachment_filename", length = 255)
    private String attachmentFilename;

    @Column(name = "attachment_stored_filename", length = 36, unique = true)
    private String attachmentStoredFilename;

    @Column(name = "attachment_content_type", length = 255)
    private String attachmentContentType;

    @Column(name = "attachment_size_bytes")
    private Long attachmentSizeBytes;

    @OneToMany(mappedBy = "message", cascade = CascadeType.ALL)
    private List<PortalMessageRecipient> recipients = new ArrayList<>();

    protected PortalMessage() {
    }

    public PortalMessage(PortalUser sender, String subject, String body) {
        this.sender = sender;
        this.subject = subject;
        this.body = body;
        this.sentAt = Instant.now();
        this.emailStatus = MessageEmailStatus.PENDING;
    }

    public void addRecipient(PortalUser user, String address) {
        recipients.add(new PortalMessageRecipient(this, user, address));
    }

    public void attach(String filename, String storedFilename, String contentType, long sizeBytes) {
        this.attachmentFilename = filename;
        this.attachmentStoredFilename = storedFilename;
        this.attachmentContentType = contentType;
        this.attachmentSizeBytes = sizeBytes;
    }

    public void setEmailStatus(MessageEmailStatus emailStatus) {
        this.emailStatus = emailStatus;
    }

    public UUID getId() {
        return id;
    }

    public PortalUser getSender() {
        return sender;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public MessageEmailStatus getEmailStatus() {
        return emailStatus;
    }

    public String getAttachmentFilename() {
        return attachmentFilename;
    }

    public String getAttachmentStoredFilename() {
        return attachmentStoredFilename;
    }

    public String getAttachmentContentType() {
        return attachmentContentType;
    }

    public Long getAttachmentSizeBytes() {
        return attachmentSizeBytes;
    }

    public List<PortalMessageRecipient> getRecipients() {
        return recipients;
    }
}
