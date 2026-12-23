package com.company.portal.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.company.portal.entity.PortalUser;
import com.company.portal.entity.PortalUserRole;

public interface PortalUserRepository extends JpaRepository<PortalUser, java.util.UUID> {

    Optional<PortalUser> findByUsernameIgnoreCase(String username);

    Optional<PortalUser> findByInviteTokenHash(String inviteTokenHash);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByRole(PortalUserRole role);

    List<PortalUser> findAllByEnabledTrue();

    List<PortalUser> findAllByOrderByCreatedAtAsc();
}
