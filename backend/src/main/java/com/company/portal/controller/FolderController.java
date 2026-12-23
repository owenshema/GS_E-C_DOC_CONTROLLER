package com.company.portal.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.company.portal.dto.FolderCreateRequest;
import com.company.portal.dto.FolderDto;
import com.company.portal.dto.FolderPathsRequest;
import com.company.portal.service.FolderService;

@RestController
@RequestMapping("/api/folders")
public class FolderController {

    private final FolderService folderService;

    public FolderController(FolderService folderService) {
        this.folderService = folderService;
    }

    @GetMapping
    public List<FolderDto> list() {
        return folderService.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FolderDto create(@Valid @RequestBody FolderCreateRequest request) {
        return folderService.create(request.name());
    }

    /** Prepares the folders for uploading a whole folder. */
    @PostMapping("/paths")
    public List<UUID> createPaths(@Valid @RequestBody FolderPathsRequest request) {
        return folderService.createPaths(request.parentId(), request.paths());
    }

    @PutMapping("/{id}")
    public FolderDto update(@PathVariable UUID id, @Valid @RequestBody FolderCreateRequest request) {
        return folderService.update(id, request.name());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        folderService.delete(id);
    }
}
