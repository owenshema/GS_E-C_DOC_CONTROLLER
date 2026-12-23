package com.company.portal.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.company.portal.entity.Team;

public interface TeamRepository extends JpaRepository<Team, UUID> {

    List<Team> findAllByOrderByDepartment_NameAscNameAsc();

    boolean existsByNameIgnoreCaseAndDepartment_Id(String name, UUID departmentId);

    boolean existsByNameIgnoreCaseAndDepartment_IdAndIdNot(String name, UUID departmentId, UUID id);

    boolean existsByDepartment_Id(UUID departmentId);
}
