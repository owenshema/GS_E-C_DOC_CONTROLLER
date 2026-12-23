package com.company.portal.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.company.portal.entity.PortalDocument;

public interface PortalDocumentRepository extends JpaRepository<PortalDocument, UUID> {

    List<PortalDocument> findAllByOrderByUploadedAtDesc();

    List<PortalDocument> findByFolder_IdOrderByUploadedAtDesc(UUID folderId);

    List<PortalDocument> findByOriginalFilenameContainingIgnoreCaseOrderByUploadedAtDesc(String name);

    List<PortalDocument> findByFolder_IdAndOriginalFilenameContainingIgnoreCaseOrderByUploadedAtDesc(
            UUID folderId,
            String name);

    boolean existsByFolder_Id(UUID folderId);

    long countByDepartment_Id(UUID departmentId);
}
