package com.company.portal.service;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.entity.PortalDocument;
import com.company.portal.repository.PortalDocumentRepository;
import com.company.portal.storage.FileStorageService;
import com.company.portal.validation.EmailAddresses;

@Service
public class DocumentForwardingService {

    private final PortalDocumentRepository documentRepository;
    private final FileStorageService fileStorageService;
    private final MailService mailService;

    public DocumentForwardingService(
            PortalDocumentRepository documentRepository,
            FileStorageService fileStorageService,
            MailService mailService) {
        this.documentRepository = documentRepository;
        this.fileStorageService = fileStorageService;
        this.mailService = mailService;
    }

    // The transaction keeps the lazily loaded folder readable while the email is built.
    @Transactional(readOnly = true)
    public void forward(UUID documentId, List<String> submittedRecipients) {
        mailService.requireConfigured();

        Set<String> recipients = new LinkedHashSet<>();
        for (String submittedRecipient : submittedRecipients) {
            String recipient = EmailAddresses.normalize(submittedRecipient);
            if (!recipient.isEmpty()) {
                recipients.add(recipient);
            }
        }
        if (recipients.isEmpty() || recipients.size() > 10) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Provide between 1 and 10 unique email addresses.");
        }

        PortalDocument document = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found."));
        Resource attachment;
        try {
            attachment = fileStorageService.load(document.getStoredFilename());
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to read the stored document.",
                    exception);
        }

        mailService.send(new MailService.Email(
                recipients,
                true,
                "GS E&C Document Portal",
                null,
                "Document shared: " + document.getOriginalFilename(),
                "A document has been forwarded to you from the GS E&C Document Portal.\n\n"
                        + "File: " + document.getOriginalFilename() + "\n"
                        + "Folder: " + document.getFolder().getName()
                        + (document.getDescription().isBlank()
                                ? ""
                                : "\n\nDescription: " + document.getDescription()),
                document.getOriginalFilename(),
                attachment));
    }
}
