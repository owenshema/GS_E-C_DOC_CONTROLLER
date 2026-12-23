package com.company.portal.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.company.portal.entity.PortalDocument;

public interface PortalDocumentRepository extends JpaRepository<PortalDocument, UUID> {

    @EntityGraph(attributePaths = {"folder", "department", "uploadedBy"})
    List<PortalDocument> findAllByOrderByUploadedAtDesc();

    @EntityGraph(attributePaths = {"folder", "department", "uploadedBy"})
    List<PortalDocument> findByFolder_IdOrderByUploadedAtDesc(UUID folderId);

    @EntityGraph(attributePaths = {"folder", "department", "uploadedBy"})
    List<PortalDocument> findByOriginalFilenameContainingIgnoreCaseOrderByUploadedAtDesc(String name);

    @EntityGraph(attributePaths = {"folder", "department", "uploadedBy"})
    List<PortalDocument> findByFolder_IdAndOriginalFilenameContainingIgnoreCaseOrderByUploadedAtDesc(
            UUID folderId,
            String name);

    List<PortalDocument> findByFolder_IdIn(Collection<UUID> folderIds);

    @Query("""
            select d.folder.id as folderId, d.uploadedBy.id as uploaderId, count(d) as documents
            from PortalDocument d group by d.folder.id, d.uploadedBy.id""")
    List<FolderContents> summarizeFolders();

    long countByDepartment_Id(UUID departmentId);
}
