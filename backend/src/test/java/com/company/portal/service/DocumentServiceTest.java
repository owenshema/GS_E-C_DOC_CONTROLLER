package com.company.portal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.entity.PortalDocument;
import com.company.portal.entity.PortalFolder;
import com.company.portal.entity.PortalUser;
import com.company.portal.entity.PortalUserRole;
import com.company.portal.repository.PortalDocumentRepository;
import com.company.portal.repository.PortalFolderRepository;
import com.company.portal.repository.PortalUserRepository;
import com.company.portal.storage.FileStorageService;

class DocumentServiceTest {

    @TempDir
    Path storageDirectory;

    private PortalDocumentRepository documentRepository;
    private PortalFolderRepository folderRepository;
    private NotificationService notificationService;
    private PortalUserRepository userRepository;
    private PortalFolder folder;
    private UUID folderId;
    private DocumentService documentService;

    @BeforeEach
    void setUp() {
        documentRepository = mock(PortalDocumentRepository.class);
        folderRepository = mock(PortalFolderRepository.class);
        notificationService = mock(NotificationService.class);
        folder = mock(PortalFolder.class);
        folderId = UUID.randomUUID();
        when(folder.getId()).thenReturn(folderId);
        when(folder.getName()).thenReturn("Project Files");
        when(folderRepository.findById(any())).thenReturn(java.util.Optional.of(folder));
        userRepository = mock(PortalUserRepository.class);
        when(userRepository.findByUsernameIgnoreCase("alice@example.com")).thenReturn(java.util.Optional.of(
                new PortalUser("alice@example.com", "Alice", "hash", PortalUserRole.USER)));
        documentService = new DocumentService(
                documentRepository,
                folderRepository,
                userRepository,
                notificationService,
                new FileStorageService(storageDirectory.toString()));
    }

    @Test
    void uploadSanitizesClientFilenameAndStoresTheFile() throws Exception {
        when(documentRepository.saveAndFlush(any(PortalDocument.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "..\\private\\spec.txt",
                "text/plain",
                "file contents".getBytes(StandardCharsets.UTF_8));

        var uploaded = documentService.upload(file, folderId, "Project specification", "alice@example.com", true);

        assertThat(uploaded.originalFilename()).isEqualTo("spec.txt");
        assertThat(uploaded.sizeBytes()).isEqualTo(file.getSize());
        assertThat(uploaded.folderId()).isEqualTo(folderId);
        assertThat(uploaded.folderName()).isEqualTo("Project Files");
        assertThat(uploaded.departmentId()).isNull();
        assertThat(uploaded.departmentName()).isNull();
        assertThat(uploaded.description()).isEqualTo("Project specification");
        assertThat(uploaded.uploadedBy()).isEqualTo("Alice");
        verify(notificationService).createForDocument(any(PortalDocument.class));
        try (var storedFiles = Files.list(storageDirectory)) {
            Path storedFile = storedFiles.findFirst().orElseThrow();
            assertThat(Files.readString(storedFile)).isEqualTo("file contents");
        }
    }

    @Test
    void removesStoredFileWhenMetadataPersistenceFails() throws Exception {
        when(documentRepository.saveAndFlush(any(PortalDocument.class)))
                .thenThrow(new DataIntegrityViolationException("database rejected document"));
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "spec.txt",
                "text/plain",
                "file contents".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> documentService.upload(file, folderId, "Project specification", "alice@example.com", true))
                .isInstanceOf(DataIntegrityViolationException.class);

        try (var storedFiles = Files.list(storageDirectory)) {
            assertThat(storedFiles).isEmpty();
        }
        verify(documentRepository).saveAndFlush(any(PortalDocument.class));
    }

    @Test
    void rejectsUnknownFolderBeforeStoringTheFile() throws Exception {
        UUID folderId = UUID.randomUUID();
        when(folderRepository.findById(folderId)).thenReturn(java.util.Optional.empty());
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "spec.txt",
                "text/plain",
                "file contents".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> documentService.upload(file, folderId, "Project specification", "alice@example.com", true))
                .isInstanceOf(ResponseStatusException.class);

        try (var storedFiles = Files.list(storageDirectory)) {
            assertThat(storedFiles).isEmpty();
        }
    }

    @Test
    void onlyTheUploaderOrAnAdminCanDelete() {
        PortalUser uploader = user("uploader", PortalUserRole.USER);
        user("other", PortalUserRole.USER);
        user("admin", PortalUserRole.ADMIN);
        PortalDocument owned = document(uploader);
        PortalDocument legacy = document(null);
        UUID ownedId = UUID.randomUUID();
        UUID legacyId = UUID.randomUUID();
        when(documentRepository.findById(ownedId)).thenReturn(java.util.Optional.of(owned));
        when(documentRepository.findById(legacyId)).thenReturn(java.util.Optional.of(legacy));

        assertThatThrownBy(() -> documentService.delete(ownedId, "other")).hasMessageContaining("403");
        assertThatThrownBy(() -> documentService.delete(legacyId, "uploader")).hasMessageContaining("403");
        verify(documentRepository, never()).delete(any(PortalDocument.class));

        documentService.delete(ownedId, "uploader");
        documentService.delete(legacyId, "admin");
        verify(documentRepository).delete(owned);
        verify(documentRepository).delete(legacy);
    }

    private PortalUser user(String username, PortalUserRole role) {
        PortalUser user = mock(PortalUser.class);
        when(user.getId()).thenReturn(UUID.randomUUID());
        when(user.getRole()).thenReturn(role);
        when(userRepository.findByUsernameIgnoreCase(username)).thenReturn(java.util.Optional.of(user));
        return user;
    }

    private PortalDocument document(PortalUser uploader) {
        return new PortalDocument(
                "spec.txt", UUID.randomUUID().toString(), "text/plain", 4, folder, null, "", uploader);
    }

    @Test
    void acceptsUploadWithoutDescription() {
        when(documentRepository.saveAndFlush(any(PortalDocument.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "spec.txt",
                "text/plain",
                "file contents".getBytes(StandardCharsets.UTF_8));

        assertThat(documentService.upload(file, folderId, "  ", "alice@example.com", true).description()).isEmpty();
        assertThat(documentService.upload(file, folderId, null, "alice@example.com", true).description()).isEmpty();
    }

    @Test
    void rejectsMissingFolderBeforeStoringTheFile() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "spec.txt",
                "text/plain",
                "file contents".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> documentService.upload(file, null, "Project specification", "alice@example.com", true))
                .isInstanceOf(ResponseStatusException.class);

        try (var storedFiles = Files.list(storageDirectory)) {
            assertThat(storedFiles).isEmpty();
        }
        verify(documentRepository, never()).saveAndFlush(any(PortalDocument.class));
    }
}
