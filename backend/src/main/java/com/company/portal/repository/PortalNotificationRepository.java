package com.company.portal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.company.portal.entity.PortalNotification;

public interface PortalNotificationRepository extends JpaRepository<PortalNotification, UUID> {

    List<PortalNotification> findAllByRecipient_IdOrderByCreatedAtDesc(UUID recipientId);

    Optional<PortalNotification> findByIdAndRecipient_Id(UUID id, UUID recipientId);

    long countByRecipient_IdAndReadAtIsNull(UUID recipientId);
}
