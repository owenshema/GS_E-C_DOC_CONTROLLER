package com.company.portal.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.company.portal.entity.PortalFolder;

public interface PortalFolderRepository extends JpaRepository<PortalFolder, UUID> {

    List<PortalFolder> findAllByOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, java.util.UUID id);
}
