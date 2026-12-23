package com.company.portal.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.company.portal.entity.PortalFolder;

public interface PortalFolderRepository extends JpaRepository<PortalFolder, UUID> {

    boolean existsByParentId(UUID parentId);
}
