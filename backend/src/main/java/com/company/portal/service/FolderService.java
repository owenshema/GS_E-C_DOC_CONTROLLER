package com.company.portal.service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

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

@Service
public class FolderService {

    private static final String PATH_SEPARATOR = " / ";

    private final PortalFolderRepository folderRepository;
    private final PortalDocumentRepository documentRepository;
    private final PortalUserRepository userRepository;
    private final FileStorage fileStorage;

    public FolderService(
            PortalFolderRepository folderRepository,
            PortalDocumentRepository documentRepository,
            PortalUserRepository userRepository,
            FileStorage fileStorage) {
        this.folderRepository = folderRepository;
        this.documentRepository = documentRepository;
        this.userRepository = userRepository;
        this.fileStorage = fileStorage;
    }

    /** Sorted so that every folder is directly followed by its subfolders. */
    @Transactional(readOnly = true)
    public List<FolderDto> list(String username) {
        PortalUser user = findUser(username);
        Map<UUID, PortalFolder> folders = folderRepository.findAll().stream()
                .collect(Collectors.toMap(PortalFolder::getId, Function.identity()));
        Set<UUID> protectedIds = protectedFolders(user, folders, documentRepository.summarizeFolders());
        return folders.values().stream()
                .map(folder -> Map.entry(names(folder, folders), folder))
                .sorted(Map.Entry.comparingByKey(FolderService::compareNames))
                .map(entry -> toDto(
                        entry.getValue(), entry.getKey(), !protectedIds.contains(entry.getValue().getId())))
                .toList();
    }

    @Transactional
    public FolderDto create(String submittedName, String username) {
        String name = normalizeName(submittedName);
        requireUniqueName(null, name, null);
        try {
            PortalFolder folder = folderRepository.saveAndFlush(new PortalFolder(name, null, findUser(username).getId()));
            return toDto(folder, List.of(name), true);
        } catch (DataIntegrityViolationException exception) {
            throw duplicateName(exception);
        }
    }

    /**
     * Finds or creates every folder on the given paths, and returns the id of the last folder of each, in
     * order. Existing folders are reused, so repeating a folder upload continues in the same place.
     */
    @Transactional
    public List<UUID> createPaths(UUID parentId, List<List<String>> paths, String username) {
        UUID creatorId = findUser(username).getId();
        if (parentId != null) {
            findFolder(parentId);
        }
        Map<FolderKey, UUID> known = new HashMap<>();
        folderRepository.findAll().forEach(folder ->
                known.put(FolderKey.of(folder.getParentId(), folder.getName()), folder.getId()));
        try {
            List<UUID> ids = new ArrayList<>(paths.size());
            for (List<String> path : paths) {
                UUID current = parentId;
                for (String submittedName : path) {
                    String name = normalizeName(submittedName);
                    FolderKey key = FolderKey.of(current, name);
                    UUID next = known.get(key);
                    if (next == null) {
                        next = folderRepository.saveAndFlush(new PortalFolder(name, current, creatorId)).getId();
                        known.put(key, next);
                    }
                    current = next;
                }
                ids.add(current);
            }
            return ids;
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Someone else just changed these folders. Try again.", exception);
        }
    }

    @Transactional
    public FolderDto update(UUID id, String submittedName) {
        String name = normalizeName(submittedName);
        PortalFolder folder = findFolder(id);
        requireUniqueName(folder.getParentId(), name, id);
        folder.rename(name);
        try {
            folderRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw duplicateName(exception);
        }
        Map<UUID, PortalFolder> folders = folderRepository.findAll().stream()
                .collect(Collectors.toMap(PortalFolder::getId, Function.identity()));
        return toDto(folder, names(folder, folders), true);
    }

    @Transactional
    public void delete(UUID id, long expectedDocuments, String username) {
        findFolder(id);
        Map<UUID, PortalFolder> folders = folderRepository.findAll().stream()
                .collect(Collectors.toMap(PortalFolder::getId, Function.identity()));
        if (protectedFolders(findUser(username), folders, documentRepository.summarizeFolders()).contains(id)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You can only delete folders you created that hold nothing from other people. Ask an administrator.");
        }
        // Innermost first, because a folder cannot be removed before its subfolders.
        List<PortalFolder> doomed = folders.values().stream()
                .filter(folder -> withParents(folder.getId(), folders).contains(id))
                .sorted(Comparator.comparingInt(
                        (PortalFolder folder) -> withParents(folder.getId(), folders).size()).reversed())
                .toList();
        List<PortalDocument> documents = documentRepository.findByFolder_IdIn(
                doomed.stream().map(PortalFolder::getId).toList());
        if (documents.size() != expectedDocuments) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The contents of this folder have changed. Refresh the page, check the folder, and try again.");
        }
        try {
            documentRepository.deleteAll(documents);
            documentRepository.flush();
            folderRepository.deleteAll(doomed);
            folderRepository.flush();
            // Last, so that nothing is lost when the database refuses.
            for (PortalDocument document : documents) {
                fileStorage.delete(document.getStoredFilename());
            }
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Someone else just changed this folder. Try again.", exception);
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Unable to remove the stored files.", exception);
        }
    }

    /**
     * The folders this user may not delete: those that someone else created or put a document in, and every
     * folder around them. A folder without a recorded creator counts as the user's when all documents in it are.
     */
    private static Set<UUID> protectedFolders(
            PortalUser user, Map<UUID, PortalFolder> folders, List<FolderContents> contents) {
        Set<UUID> result = new HashSet<>();
        if (user.getRole() == PortalUserRole.ADMIN) {
            return result;
        }
        Set<UUID> filled = new HashSet<>();
        for (FolderContents content : contents) {
            List<UUID> around = withParents(content.getFolderId(), folders);
            filled.addAll(around);
            if (!user.getId().equals(content.getUploaderId())) {
                result.addAll(around);
            }
        }
        for (PortalFolder folder : folders.values()) {
            boolean own = folder.getCreatedById() == null
                    ? filled.contains(folder.getId())
                    : folder.getCreatedById().equals(user.getId());
            if (!own) {
                result.addAll(withParents(folder.getId(), folders));
            }
        }
        return result;
    }

    private static List<UUID> withParents(UUID id, Map<UUID, PortalFolder> folders) {
        List<UUID> ids = new ArrayList<>();
        for (PortalFolder current = folders.get(id); current != null; current = folders.get(current.getParentId())) {
            ids.add(current.getId());
        }
        return ids;
    }

    private PortalUser findUser(String username) {
        return userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User account not found."));
    }

    private PortalFolder findFolder(UUID id) {
        return folderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Folder not found."));
    }

    private void requireUniqueName(UUID parentId, String name, UUID ignoredId) {
        FolderKey key = FolderKey.of(parentId, name);
        boolean taken = folderRepository.findAll().stream()
                .filter(folder -> !folder.getId().equals(ignoredId))
                .anyMatch(folder -> FolderKey.of(folder.getParentId(), folder.getName()).equals(key));
        if (taken) {
            throw duplicateName(null);
        }
    }

    private static List<String> names(PortalFolder folder, Map<UUID, PortalFolder> folders) {
        List<String> names = new ArrayList<>();
        for (PortalFolder current = folder; current != null; current = folders.get(current.getParentId())) {
            names.addFirst(current.getName());
        }
        return names;
    }

    private static int compareNames(List<String> first, List<String> second) {
        Comparator<String> byName = String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());
        for (int index = 0; index < Math.min(first.size(), second.size()); index++) {
            int order = byName.compare(first.get(index), second.get(index));
            if (order != 0) {
                return order;
            }
        }
        return Integer.compare(first.size(), second.size());
    }

    private static FolderDto toDto(PortalFolder folder, List<String> names, boolean deletable) {
        return new FolderDto(
                folder.getId(),
                folder.getName(),
                folder.getParentId(),
                String.join(PATH_SEPARATOR, names),
                folder.getCreatedAt(),
                deletable);
    }

    private static String normalizeName(String submittedName) {
        String name = submittedName == null ? "" : submittedName.trim();
        if (name.isBlank() || name.length() > 120 || name.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Folder names must be 1 to 120 characters.");
        }
        return name;
    }

    private static ResponseStatusException duplicateName(Exception cause) {
        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                "A folder with that name already exists.",
                cause);
    }

    private record FolderKey(UUID parentId, String name) {

        static FolderKey of(UUID parentId, String name) {
            return new FolderKey(parentId, name.toLowerCase(Locale.ROOT));
        }
    }
}
