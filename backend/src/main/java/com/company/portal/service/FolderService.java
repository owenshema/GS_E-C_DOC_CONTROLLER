package com.company.portal.service;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.dto.FolderDto;
import com.company.portal.entity.PortalFolder;
import com.company.portal.repository.PortalDocumentRepository;
import com.company.portal.repository.PortalFolderRepository;

@Service
public class FolderService {

    private final PortalFolderRepository folderRepository;
    private final PortalDocumentRepository documentRepository;

    public FolderService(
            PortalFolderRepository folderRepository,
            PortalDocumentRepository documentRepository) {
        this.folderRepository = folderRepository;
        this.documentRepository = documentRepository;
    }

    @Transactional(readOnly = true)
    public List<FolderDto> list() {
        return folderRepository.findAllByOrderByNameAsc().stream()
                .map(folder -> new FolderDto(folder.getId(), folder.getName(), folder.getCreatedAt()))
                .toList();
    }

    @Transactional
    public FolderDto create(String submittedName) {
        String name = submittedName == null ? "" : submittedName.trim();
        if (name.isBlank() || name.length() > 120 || name.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Folder names must be 1 to 120 characters.");
        }
        if (folderRepository.existsByNameIgnoreCase(name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A folder with that name already exists.");
        }

        try {
            PortalFolder folder = folderRepository.saveAndFlush(new PortalFolder(name));
            return new FolderDto(folder.getId(), folder.getName(), folder.getCreatedAt());
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A folder with that name already exists.", exception);
        }
    }

    @Transactional
    public FolderDto update(java.util.UUID id, String submittedName) {
        String name = normalizeName(submittedName);
        PortalFolder folder = folderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Folder not found."));
        if (folderRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw duplicateName();
        }
        folder.rename(name);
        try {
            folderRepository.flush();
            return new FolderDto(folder.getId(), folder.getName(), folder.getCreatedAt());
        } catch (DataIntegrityViolationException exception) {
            throw duplicateName(exception);
        }
    }

    @Transactional
    public void delete(java.util.UUID id) {
        PortalFolder folder = folderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Folder not found."));
        if (documentRepository.existsByFolder_Id(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This folder still contains documents. Move or delete them first.");
        }
        folderRepository.delete(folder);
    }

    private static String normalizeName(String submittedName) {
        String name = submittedName == null ? "" : submittedName.trim();
        if (name.isBlank() || name.length() > 120 || name.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Folder names must be 1 to 120 characters.");
        }
        return name;
    }

    private static ResponseStatusException duplicateName() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "A folder with that name already exists.");
    }

    private static ResponseStatusException duplicateName(Exception cause) {
        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                "A folder with that name already exists.",
                cause);
    }
}
