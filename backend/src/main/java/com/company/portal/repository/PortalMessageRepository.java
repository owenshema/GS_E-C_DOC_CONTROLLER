package com.company.portal.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.company.portal.entity.MessageEmailStatus;
import com.company.portal.entity.PortalMessage;

public interface PortalMessageRepository extends JpaRepository<PortalMessage, UUID> {

    List<PortalMessage> findTop200BySender_IdOrderBySentAtDesc(UUID senderId);

    @Transactional
    @Modifying
    @Query("update PortalMessage m set m.emailStatus = :status where m.id = :id")
    void updateEmailStatus(@Param("id") UUID id, @Param("status") MessageEmailStatus status);
}
