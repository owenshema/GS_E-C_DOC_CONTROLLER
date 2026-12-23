package com.company.portal.service;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.dto.DocumentDto;
import com.company.portal.entity.Department;
import com.company.portal.entity.PortalDocument;
import com.company.portal.entity.PortalFolder;
import com.company.portal.entity.PortalUser;
import com.company.portal.entity.PortalUserRole;
import com.company.portal.repository.PortalDocumentRepository;
import com.company.portal.repository.PortalFolderRepository;
import com.company.portal.repository.PortalUserRepository;
import com.company.portal.storage.FileStorage;

@Service
public class DocumentService {

    static final long MAX_FILE_SIZE = 25L * 1024 * 1024;
    private static final int MAX_FILENAME_LENGTH = 255;

    private final PortalDocumentRepository documentRepository;
    private final PortalFolderRepository folderRepository;
    private final PortalUserRepository userRepository;
    private final NotificationService notificationService;
    private final FileStorage fileStorageService;

    public DocumentService(
            PortalDocumentRepository documentRepository,
            PortalFolderRepository folderRepository,
            PortalUserRepository userRepository,
            NotificationService notificationService,
            FileStorage fileStorageService) {
        this.documentRepository = documentRepository;
        this.folderRepository = folderRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.fileStorageService = fileStorageService;
    }

    @Transactional(readOnly = true)
    public List<DocumentDto> list(String search, UUID folderId) {
        String query = search == null ? "" : search.trim();
        if (query.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search text is too long.");
        }

        List<PortalDocument> documents;
        if (query.isEmpty() && folderId == null) {
            documents = documentRepository.findAllByOrderByUploadedAtDesc();
        } else if (query.isEmpty()) {
            documents = documentRepository.findByFolder_IdOrderByUploadedAtDesc(folderId);
        } else if (folderId == null) {
            documents = documentRepository
                    .findByOriginalFilenameContainingIgnoreCaseOrderByUploadedAtDesc(query);
        } else {
            documents = documentRepository
                    .findByFolder_IdAndOriginalFilenameContainingIgnoreCaseOrderByUploadedAtDesc(
                            folderId, query);
        }
        return documents.stream().map(this::toDto).toList();
    }

    /** Folder uploads turn off `notifyUsers`, so that hundreds of files do not flood everyone. */
    @Transactional
    public DocumentDto upload(
            MultipartFile file,
            UUID folderId,
            String submittedDescription,
            String uploaderUsername,
            boolean notifyUsers) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a non-empty file.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Files must be 25 MB or smaller.");
        }

        String originalFilename = safeOriginalFilename(file.getOriginalFilename());
        if (folderId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a folder for this document.");
        }
        PortalFolder folder = folderRepository.findById(folderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Folder not found."));
        String description = submittedDescription == null ? "" : submittedDescription.trim();
        if (description.length() > 2000
                || description.chars().anyMatch(character ->
                        Character.isISOControl(character)
                                && character != '\n'
                                && character != '\r'
                                && character != '\t')) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Descriptions can have up to 2000 characters.");
        }
        PortalUser uploader = findUser(uploaderUsername);
        String contentType = file.getContentType() == null
                ? "application/octet-stream"
                : file.getContentType();

        String storedFilename;
        try {
            storedFilename = fileStorageService.store(file);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to store the uploaded file.", exception);
        }

        PortalDocument document = new PortalDocument(
                originalFilename,
                storedFilename,
                contentType,
                file.getSize(),
                folder,
                null,
                description,
                uploader);
        try {
            PortalDocument savedDocument = documentRepository.saveAndFlush(document);
            if (notifyUsers) {
                notificationService.createForDocument(savedDocument);
            }
            return toDto(savedDocument);
        } catch (DataAccessException exception) {
            try {
                fileStorageService.delete(storedFilename);
            } catch (IOException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw exception;
        }
    }

    @Transactional
    public DocumentDto move(UUID id, UUID folderId) {
        PortalDocument document = findDocument(id);
        document.moveTo(folderRepository.findById(folderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Folder not found.")));
        return toDto(document);
    }

    @Transactional(readOnly = true)
    public DownloadDocument getForDownload(UUID id) {
        PortalDocument document = findDocument(id);
        return new DownloadDocument(
                document.getOriginalFilename(),
                document.getStoredFilename(),
                document.getSizeBytes());
    }

    /** Only the uploader and admins may delete. Documents without a recorded uploader are admin-only. */
    @Transactional
    public void delete(UUID id, String username) {
        PortalDocument document = findDocument(id);
        PortalUser user = findUser(username);
        boolean uploader = document.getUploadedBy() != null
                && document.getUploadedBy().getId().equals(user.getId());
        if (!uploader && user.getRole() != PortalUserRole.ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Only the uploader or an administrator can delete this document.");
        }
        try {
            fileStorageService.delete(document.getStoredFilename());
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to remove the stored file.", exception);
        }
        documentRepository.delete(document);
    }

    private PortalUser findUser(String username) {
        return userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User account not found."));
    }

    private PortalDocument findDocument(UUID id) {
        return documentRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found."));
    }

    private DocumentDto toDto(PortalDocument document) {
        PortalFolder folder = document.getFolder();
        Department department = document.getDepartment();
        return new DocumentDto(
                document.getId(),
                document.getOriginalFilename(),
                document.getContentType(),
                document.getSizeBytes(),
                document.getUploadedAt(),
                folder == null ? null : folder.getId(),
                folder == null ? null : folder.getName(),
                department == null ? null : department.getId(),
                department == null ? null : department.getName(),
                document.getDescription(),
                document.getUploadedBy() == null ? null : document.getUploadedBy().getId(),
                document.getUploadedBy() == null ? null : document.getUploadedBy().getDisplayName());
    }

    static String safeOriginalFilename(String submittedFilename) {
        if (submittedFilename == null || submittedFilename.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The uploaded file needs a filename.");
        }
        String normalized = submittedFilename.replace('\\', '/');
        String filename = normalized.substring(normalized.lastIndexOf('/') + 1).trim();
        if (filename.isEmpty()
                || filename.equals(".")
                || filename.equals("..")
                || filename.length() > MAX_FILENAME_LENGTH
                || filename.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The filename is invalid.");
        }
        return filename;
    }

    public record DownloadDocument(String originalFilename, String storedFilename, long sizeBytes) {
    }
}
