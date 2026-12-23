package com.company.portal.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.dto.ContactDto;
import com.company.portal.dto.MessageDto;
import com.company.portal.service.DocumentService;
import com.company.portal.service.MessageService;
import com.company.portal.storage.FileStorageService;

@RestController
@RequestMapping("/api/messages")
public class MessageController {

    private final MessageService messageService;
    private final FileStorageService fileStorageService;

    public MessageController(MessageService messageService, FileStorageService fileStorageService) {
        this.messageService = messageService;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping("/inbox")
    public List<MessageDto> inbox(Authentication authentication) {
        return messageService.inbox(authentication.getName());
    }

    @GetMapping("/sent")
    public List<MessageDto> sent(Authentication authentication) {
        return messageService.sent(authentication.getName());
    }

    @GetMapping("/contacts")
    public List<ContactDto> contacts() {
        return messageService.contacts();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MessageDto send(
            Authentication authentication,
            @RequestParam("to") List<String> recipients,
            @RequestParam String subject,
            @RequestParam String body,
            @RequestParam(required = false) MultipartFile file,
            @RequestParam(required = false) UUID documentId) {
        return messageService.send(authentication.getName(), recipients, subject, body, file, documentId);
    }

    @PutMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@PathVariable UUID id, Authentication authentication) {
        messageService.markRead(id, authentication.getName());
    }

    @GetMapping("/{id}/attachment")
    public ResponseEntity<Resource> attachment(@PathVariable UUID id, Authentication authentication) {
        DocumentService.DownloadDocument attachment = messageService.getAttachment(id, authentication.getName());
        Resource resource;
        try {
            resource = fileStorageService.load(attachment.storedFilename());
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Unable to read the attachment.", exception);
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(attachment.sizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(attachment.originalFilename(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(resource);
    }
}
