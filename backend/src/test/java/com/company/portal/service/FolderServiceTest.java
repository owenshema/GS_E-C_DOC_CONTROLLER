package com.company.portal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.company.portal.dto.FolderDto;
import com.company.portal.entity.PortalFolder;
import com.company.portal.repository.PortalDocumentRepository;
import com.company.portal.repository.PortalFolderRepository;

class FolderServiceTest {

    private final List<PortalFolder> saved = new ArrayList<>();
    private PortalFolderRepository folderRepository;
    private FolderService folderService;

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
        folderService = new FolderService(folderRepository, mock(PortalDocumentRepository.class));
    }

    @Test
    void createsNestedFoldersOnceAndReusesThem() {
        List<List<String>> paths = List.of(
                List.of("Project", "Drawings", "2025"), List.of("Project"), List.of("project", "Reports"));

        List<UUID> first = folderService.createPaths(null, paths);
        List<UUID> second = folderService.createPaths(null, paths);

        assertThat(second).isEqualTo(first);
        assertThat(folderService.list()).extracting(FolderDto::path).containsExactly(
                "Project", "Project / Drawings", "Project / Drawings / 2025", "Project / Reports");
    }

    @Test
    void sameNameIsAllowedInDifferentFoldersOnly() {
        UUID general = folderService.create("General").id();
        folderService.createPaths(general, List.of(List.of("General")));

        assertThat(folderService.list()).extracting(FolderDto::path)
                .containsExactly("General", "General / General");
        assertThatThrownBy(() -> folderService.create("general")).hasMessageContaining("already exists");
    }

    @Test
    void refusesUnknownParentsAndFoldersWithSubfolders() {
        assertThatThrownBy(() -> folderService.createPaths(UUID.randomUUID(), List.of(List.of("A"))))
                .hasMessageContaining("not found");
        UUID id = folderService.create("A").id();
        when(folderRepository.existsByParentId(id)).thenReturn(true);
        assertThatThrownBy(() -> folderService.delete(id)).hasMessageContaining("contains folders");
    }
}
