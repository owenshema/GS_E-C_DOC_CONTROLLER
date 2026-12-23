package com.company.portal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.company.portal.entity.PortalMessageRecipient;

public interface PortalMessageRecipientRepository extends JpaRepository<PortalMessageRecipient, UUID> {

    @EntityGraph(attributePaths = {"message", "message.sender"})
    List<PortalMessageRecipient> findTop200ByUser_IdOrderByMessage_SentAtDesc(UUID userId);

    Optional<PortalMessageRecipient> findByMessage_IdAndUser_Id(UUID messageId, UUID userId);
}
