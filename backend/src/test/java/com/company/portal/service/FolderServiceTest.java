package com.company.portal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.company.portal.dto.FolderDto;
import com.company.portal.entity.PortalDocument;
import com.company.portal.entity.PortalFolder;
import com.company.portal.entity.PortalUser;
import com.company.portal.entity.PortalUserRole;
import com.company.portal.repository.FolderContents;
import com.company.portal.repository.PortalDocumentRepository;
import com.company.portal.repository.PortalFolderRepository;
import com.company.portal.repository.PortalUserRepository;
import com.company.portal.storage.FileStorage;

class FolderServiceTest {

    private final List<PortalFolder> saved = new ArrayList<>();
    private PortalFolderRepository folderRepository;
    private FolderService folderService;
    private PortalDocumentRepository documentRepository;
    private FileStorage fileStorage;
    private final List<FolderContents> contents = new ArrayList<>();
    private final List<PortalDocument> documents = new ArrayList<>();

    @BeforeEach
    void setUp() {
        folderRepository = mock(PortalFolderRepository.class);
        when(folderRepository.findAll()).thenAnswer(call -> List.copyOf(saved));
        when(folderRepository.findById(any())).thenAnswer(call -> saved.stream()
                .filter(folder -> folder.getId().equals(call.getArgument(0))).findFirst());
        when(folderRepository.saveAndFlush(any(PortalFolder.class))).thenAnswer(call -> {
            PortalFolder folder = call.getArgument(0);
            ReflectionTestUtils.setField(folder, "id", UUID.randomUUID());
            saved.add(folder);
            return folder;
        });
        documentRepository = mock(PortalDocumentRepository.class);
        when(documentRepository.summarizeFolders()).thenAnswer(call -> contents);
        when(documentRepository.findByFolder_IdIn(any())).thenAnswer(call -> documents);
        PortalUserRepository userRepository = mock(PortalUserRepository.class);
        for (String name : List.of("ann", "ben", "admin")) {
            PortalUser user = new PortalUser(
                    name, name, "hash", name.equals("admin") ? PortalUserRole.ADMIN : PortalUserRole.USER);
            ReflectionTestUtils.setField(user, "id", UUID.nameUUIDFromBytes(name.getBytes()));
            when(userRepository.findByUsernameIgnoreCase(name)).thenReturn(Optional.of(user));
        }
        fileStorage = mock(FileStorage.class);
        folderService = new FolderService(folderRepository, documentRepository, userRepository, fileStorage);
    }

    @Test
    void createsNestedFoldersOnceAndReusesThem() {
        List<List<String>> paths = List.of(
                List.of("Project", "Drawings", "2025"), List.of("Project"), List.of("project", "Reports"));

        List<UUID> first = folderService.createPaths(null, paths, "ann");
        List<UUID> second = folderService.createPaths(null, paths, "ann");

        assertThat(second).isEqualTo(first);
        assertThat(folderService.list("ann")).extracting(FolderDto::path).containsExactly(
                "Project", "Project / Drawings", "Project / Drawings / 2025", "Project / Reports");
    }

    @Test
    void sameNameIsAllowedInDifferentFoldersOnly() {
        UUID general = folderService.create("General", "ann").id();
        folderService.createPaths(general, List.of(List.of("General")), "ann");

        assertThat(folderService.list("ann")).extracting(FolderDto::path)
                .containsExactly("General", "General / General");
        assertThatThrownBy(() -> folderService.create("general", "ann")).hasMessageContaining("already exists");
    }

    @Test
    void refusesUnknownParents() {
        assertThatThrownBy(() -> folderService.createPaths(UUID.randomUUID(), List.of(List.of("A")), "ann"))
                .hasMessageContaining("not found");
    }

    @Test
    void deletesOwnFolderWithEverythingInsideInnermostFirst() throws Exception {
        List<UUID> ids = folderService.createPaths(
                null, List.of(List.of("A"), List.of("A", "B"), List.of("A", "B", "C"), List.of("Other")), "ann");
        addDocument(ids.get(2), "ann");

        folderService.delete(ids.get(0), 1, "ann");

        verify(documentRepository).deleteAll(documents);
        verify(fileStorage).delete("stored");
        verify(folderRepository).deleteAll(argThat((Iterable<PortalFolder> folders) -> {
            List<String> names = new ArrayList<>();
            folders.forEach(folder -> names.add(folder.getName()));
            return names.equals(List.of("C", "B", "A"));
        }));
    }

    @Test
    void protectsWhatOtherPeoplePutInside() {
        List<UUID> ids = folderService.createPaths(null, List.of(List.of("A"), List.of("A", "B")), "ann");
        assertThatThrownBy(() -> folderService.delete(ids.get(0), 0, "ben")).hasMessageContaining("folders you created");
        addDocument(ids.get(1), "ben");

        assertThat(folderService.list("ann")).extracting(FolderDto::deletable).containsExactly(false, false);
        assertThat(folderService.list("admin")).extracting(FolderDto::deletable).containsExactly(true, true);
        assertThatThrownBy(() -> folderService.delete(ids.get(0), 1, "ann")).hasMessageContaining("folders you created");
        verify(folderRepository, never()).deleteAll(any());
        folderService.delete(ids.get(0), 1, "admin");
    }

    @Test
    void anotherPersonsSubfolderProtectsTheFoldersAroundIt() {
        UUID outer = folderService.create("A", "ann").id();
        folderService.createPaths(outer, List.of(List.of("Bens")), "ben");

        assertThat(folderService.list("ann")).extracting(FolderDto::deletable).containsExactly(false, false);
        assertThat(folderService.list("ben")).extracting(FolderDto::deletable).containsExactly(false, true);
    }

    @Test
    void refusesWhenTheContentsChangedAfterTheQuestion() {
        UUID id = folderService.create("A", "ann").id();
        addDocument(id, "ann");

        assertThatThrownBy(() -> folderService.delete(id, 0, "ann")).hasMessageContaining("have changed");
        verify(documentRepository, never()).deleteAll(any());
    }

    @Test
    void folderWithoutRecordedCreatorFollowsItsDocuments() {
        UUID id = folderService.create("Old", "ann").id();
        ReflectionTestUtils.setField(saved.getFirst(), "createdById", null);
        assertThat(folderService.list("ann").getFirst().deletable()).isFalse();
        addDocument(id, "ann");
        assertThat(folderService.list("ann").getFirst().deletable()).isTrue();
        addDocument(id, null);
        assertThat(folderService.list("ann").getFirst().deletable()).isFalse();
    }

    private void addDocument(UUID folderId, String uploader) {
        FolderContents content = mock(FolderContents.class);
        when(content.getFolderId()).thenReturn(folderId);
        when(content.getUploaderId()).thenReturn(
                uploader == null ? null : UUID.nameUUIDFromBytes(uploader.getBytes()));
        contents.add(content);
        documents.add(new PortalDocument("a.pdf", "stored", "application/pdf", 1, null, null, "", null));
    }
}
