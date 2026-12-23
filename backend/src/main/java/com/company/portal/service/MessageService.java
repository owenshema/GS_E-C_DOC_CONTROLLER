package com.company.portal.service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.dto.ContactDto;
import com.company.portal.dto.MessageDto;
import com.company.portal.entity.MessageEmailStatus;
import com.company.portal.entity.PortalDocument;
import com.company.portal.entity.PortalMessage;
import com.company.portal.entity.PortalMessageRecipient;
import com.company.portal.entity.PortalUser;
import com.company.portal.repository.PortalDocumentRepository;
import com.company.portal.repository.PortalMessageRecipientRepository;
import com.company.portal.repository.PortalMessageRepository;
import com.company.portal.repository.PortalUserRepository;
import com.company.portal.storage.FileStorageService;
import com.company.portal.validation.EmailAddresses;

@Service
public class MessageService {

    private static final int MAX_RECIPIENTS = 10;

    private final PortalMessageRepository messageRepository;
    private final PortalMessageRecipientRepository recipientRepository;
    private final PortalUserRepository userRepository;
    private final PortalDocumentRepository documentRepository;
    private final FileStorageService fileStorageService;
    private final MailService mailService;

    public MessageService(
            PortalMessageRepository messageRepository,
            PortalMessageRecipientRepository recipientRepository,
            PortalUserRepository userRepository,
            PortalDocumentRepository documentRepository,
            FileStorageService fileStorageService,
            MailService mailService) {
        this.messageRepository = messageRepository;
        this.recipientRepository = recipientRepository;
        this.userRepository = userRepository;
        this.documentRepository = documentRepository;
        this.fileStorageService = fileStorageService;
        this.mailService = mailService;
    }

    @Transactional(readOnly = true)
    public List<MessageDto> inbox(String username) {
        return recipientRepository
                .findTop200ByUser_IdOrderByMessage_SentAtDesc(findUser(username).getId()).stream()
                .map(recipient -> toDto(recipient.getMessage(), recipient))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MessageDto> sent(String username) {
        return messageRepository.findTop200BySender_IdOrderBySentAtDesc(findUser(username).getId()).stream()
                .map(message -> toDto(message, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ContactDto> contacts() {
        return userRepository.findAllByEnabledTrue().stream()
                .map(user -> new ContactDto(user.getDisplayName(), addressOf(user)))
                .sorted((left, right) -> left.displayName().compareToIgnoreCase(right.displayName()))
                .toList();
    }

    /**
     * Saves the message to portal inboxes first, then emails it. This is deliberately not one transaction:
     * a slow or failing mail server must not hold a database connection or lose the inbox copy.
     */
    public MessageDto send(
            String senderUsername,
            List<String> submittedRecipients,
            String submittedSubject,
            String submittedBody,
            MultipartFile file,
            UUID documentId) {
        PortalUser sender = findUser(senderUsername);
        String subject = validateSubject(submittedSubject);
        String body = validateBody(submittedBody);
        Map<String, PortalUser> recipients = resolveRecipients(submittedRecipients);
        if (recipients.values().stream().allMatch(user -> user == null)) {
            // Nobody has a portal inbox, so email is the only way to deliver this.
            mailService.requireConfigured();
        }

        PortalMessage message = new PortalMessage(sender, subject, body);
        recipients.forEach((address, user) -> message.addRecipient(user, address));
        storeAttachment(message, file, documentId);

        try {
            messageRepository.saveAndFlush(message);
        } catch (RuntimeException exception) {
            deleteAttachment(message, exception);
            throw exception;
        }

        MessageEmailStatus status = email(message, sender, recipients);
        messageRepository.updateEmailStatus(message.getId(), status);
        message.setEmailStatus(status);
        return toDto(message, null);
    }

    @Transactional
    public void markRead(UUID messageId, String username) {
        recipientRepository.findByMessage_IdAndUser_Id(messageId, findUser(username).getId())
                .orElseThrow(MessageService::notFound)
                .markRead();
    }

    @Transactional(readOnly = true)
    public DocumentService.DownloadDocument getAttachment(UUID messageId, String username) {
        PortalUser user = findUser(username);
        PortalMessage message = messageRepository.findById(messageId).orElseThrow(MessageService::notFound);
        boolean allowed = message.getSender().getId().equals(user.getId())
                || recipientRepository.findByMessage_IdAndUser_Id(messageId, user.getId()).isPresent();
        if (!allowed || message.getAttachmentStoredFilename() == null) {
            throw notFound();
        }
        return new DocumentService.DownloadDocument(
                message.getAttachmentFilename(),
                message.getAttachmentStoredFilename(),
                message.getAttachmentSizeBytes());
    }

    private Map<String, PortalUser> resolveRecipients(List<String> submittedRecipients) {
        Map<String, PortalUser> recipients = new LinkedHashMap<>();
        for (String submitted : submittedRecipients == null ? List.<String>of() : submittedRecipients) {
            String entry = EmailAddresses.normalize(submitted);
            if (entry.isEmpty()) {
                continue;
            }
            PortalUser user = userRepository.findByUsernameIgnoreCase(entry)
                    .filter(PortalUser::isEnabled)
                    .orElse(null);
            if (user == null && !EmailAddresses.isValid(entry)) {
                throw badRequest("“" + entry + "” is not a valid email address or portal user.");
            }
            recipients.put(entry, user);
        }
        if (recipients.isEmpty() || recipients.size() > MAX_RECIPIENTS) {
            throw badRequest("Add between 1 and " + MAX_RECIPIENTS + " recipients.");
        }
        return recipients;
    }

    private void storeAttachment(PortalMessage message, MultipartFile file, UUID documentId) {
        boolean hasFile = file != null && !file.isEmpty();
        if (hasFile && documentId != null) {
            throw badRequest("Attach either a file or a portal document, not both.");
        }
        try {
            if (hasFile) {
                if (file.getSize() > DocumentService.MAX_FILE_SIZE) {
                    throw new ResponseStatusException(
                            HttpStatus.PAYLOAD_TOO_LARGE, "Files must be 25 MB or smaller.");
                }
                String filename = DocumentService.safeOriginalFilename(file.getOriginalFilename());
                message.attach(
                        filename,
                        fileStorageService.store(file),
                        file.getContentType() == null ? "application/octet-stream" : file.getContentType(),
                        file.getSize());
            } else if (documentId != null) {
                PortalDocument document = documentRepository.findById(documentId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found."));
                // A copy keeps the attachment available if the library document is deleted later.
                message.attach(
                        document.getOriginalFilename(),
                        fileStorageService.copy(document.getStoredFilename()),
                        document.getContentType(),
                        document.getSizeBytes());
            }
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Unable to store the attachment.", exception);
        }
    }

    private void deleteAttachment(PortalMessage message, RuntimeException cause) {
        if (message.getAttachmentStoredFilename() == null) {
            return;
        }
        try {
            fileStorageService.delete(message.getAttachmentStoredFilename());
        } catch (IOException cleanupException) {
            cause.addSuppressed(cleanupException);
        }
    }

    private MessageEmailStatus email(PortalMessage message, PortalUser sender, Map<String, PortalUser> recipients) {
        List<String> addresses = new ArrayList<>();
        recipients.forEach((entry, user) -> {
            String address = user == null ? entry : addressOf(user);
            if (EmailAddresses.isValid(address)) {
                addresses.add(address);
            }
        });
        if (addresses.isEmpty()) {
            return MessageEmailStatus.NOT_NEEDED;
        }
        if (!mailService.isConfigured()) {
            return MessageEmailStatus.NOT_CONFIGURED;
        }
        String senderAddress = addressOf(sender);
        try {
            mailService.send(new MailService.Email(
                    addresses,
                    false,
                    sender.getDisplayName() + " via GS E&C Document Portal",
                    EmailAddresses.isValid(senderAddress) ? senderAddress : null,
                    message.getSubject(),
                    message.getBody()
                            + "\n\n--\nSent by " + sender.getDisplayName() + " (" + senderAddress
                            + ") from the GS E&C Document Portal.",
                    message.getAttachmentFilename(),
                    message.getAttachmentStoredFilename() == null
                            ? null
                            : fileStorageService.load(message.getAttachmentStoredFilename())));
            return MessageEmailStatus.SENT;
        } catch (ResponseStatusException | IOException exception) {
            return MessageEmailStatus.FAILED;
        }
    }

    private PortalUser findUser(String username) {
        return userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User account not found."));
    }

    /** The username is the email address; older accounts without one are addressed by plain username. */
    private static String addressOf(PortalUser user) {
        return user.getUsername();
    }

    private static String validateSubject(String submitted) {
        String subject = submitted == null ? "" : submitted.trim();
        if (subject.isEmpty() || subject.length() > 200 || subject.chars().anyMatch(Character::isISOControl)) {
            throw badRequest("Subjects must be 1 to 200 characters.");
        }
        return subject;
    }

    private static String validateBody(String submitted) {
        String body = submitted == null ? "" : submitted.trim();
        if (body.isEmpty() || body.length() > 10000 || body.indexOf('\0') >= 0) {
            throw badRequest("Messages must be 1 to 10,000 characters.");
        }
        return body;
    }

    private static MessageDto toDto(PortalMessage message, PortalMessageRecipient recipient) {
        PortalUser sender = message.getSender();
        return new MessageDto(
                message.getId(),
                sender.getDisplayName(),
                addressOf(sender),
                message.getRecipients().stream().map(PortalMessageRecipient::getAddress).toList(),
                message.getSubject(),
                message.getBody(),
                message.getSentAt(),
                recipient == null ? null : recipient.getReadAt(),
                message.getEmailStatus().name(),
                message.getAttachmentFilename(),
                message.getAttachmentContentType(),
                message.getAttachmentSizeBytes());
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found.");
    }
}
