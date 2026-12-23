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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.dto.DocumentDto;
import com.company.portal.dto.DocumentMoveRequest;
import com.company.portal.dto.ForwardDocumentRequest;
import com.company.portal.service.DocumentService;
import com.company.portal.service.DocumentForwardingService;
import com.company.portal.storage.FileStorage;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService documentService;
    private final DocumentForwardingService forwardingService;
    private final FileStorage fileStorageService;

    public DocumentController(
            DocumentService documentService,
            DocumentForwardingService forwardingService,
            FileStorage fileStorageService) {
        this.documentService = documentService;
        this.forwardingService = forwardingService;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping
    public List<DocumentDto> list(
            @RequestParam(required = false, defaultValue = "") String search,
            @RequestParam(required = false) UUID folderId) {
        return documentService.list(search, folderId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentDto> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam UUID folderId,
            @RequestParam(required = false, defaultValue = "") String description,
            @RequestParam(required = false, defaultValue = "true") boolean notify,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.upload(
                        file, folderId, description, authentication.getName(), notify));
    }

    @PutMapping("/{id}/folder")
    public DocumentDto move(@PathVariable UUID id, @Valid @RequestBody DocumentMoveRequest request) {
        return documentService.move(id, request.folderId());
    }

    @PostMapping("/{id}/forward")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forward(@PathVariable UUID id, @Valid @RequestBody ForwardDocumentRequest request) {
        forwardingService.forward(id, request.recipients());
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable UUID id) {
        DocumentService.DownloadDocument document = documentService.getForDownload(id);
        Resource resource;
        try {
            resource = fileStorageService.load(document.storedFilename());
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to read the stored file.", exception);
        }

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(document.sizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(document.originalFilename(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(resource);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, Authentication authentication) {
        documentService.delete(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
