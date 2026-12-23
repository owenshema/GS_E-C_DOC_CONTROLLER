package com.company.portal.service;

import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.dto.TeamDto;
import com.company.portal.entity.Department;
import com.company.portal.entity.Team;
import com.company.portal.repository.DepartmentRepository;
import com.company.portal.repository.TeamRepository;

@Service
public class TeamService {

    private final TeamRepository teamRepository;
    private final DepartmentRepository departmentRepository;

    public TeamService(TeamRepository teamRepository, DepartmentRepository departmentRepository) {
        this.teamRepository = teamRepository;
        this.departmentRepository = departmentRepository;
    }

    @Transactional(readOnly = true)
    public List<TeamDto> list() {
        return teamRepository.findAllByOrderByDepartment_NameAscNameAsc().stream()
                .map(TeamService::toDto)
                .toList();
    }

    @Transactional
    public TeamDto create(String submittedName, UUID departmentId) {
        String name = normalizeName(submittedName);
        Department department = findDepartment(departmentId);
        if (teamRepository.existsByNameIgnoreCaseAndDepartment_Id(name, departmentId)) {
            throw duplicateName();
        }
        try {
            return toDto(teamRepository.saveAndFlush(new Team(name, department)));
        } catch (DataIntegrityViolationException exception) {
            throw duplicateName(exception);
        }
    }

    @Transactional
    public TeamDto update(UUID id, String submittedName, UUID departmentId) {
        String name = normalizeName(submittedName);
        Team team = teamRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found."));
        Department department = findDepartment(departmentId);
        if (teamRepository.existsByNameIgnoreCaseAndDepartment_IdAndIdNot(name, departmentId, id)) {
            throw duplicateName();
        }
        team.update(name, department);
        try {
            return toDto(teamRepository.saveAndFlush(team));
        } catch (DataIntegrityViolationException exception) {
            throw duplicateName(exception);
        }
    }

    @Transactional
    public void delete(UUID id) {
        Team team = teamRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found."));
        teamRepository.delete(team);
    }

    private Department findDepartment(UUID id) {
        return departmentRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Department not found."));
    }

    private static String normalizeName(String submittedName) {
        String name = submittedName == null ? "" : submittedName.trim();
        if (name.isBlank() || name.length() > 120 || name.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Names must be 1 to 120 characters.");
        }
        return name;
    }

    private static ResponseStatusException duplicateName() {
        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                "A team with that name already exists in this department.");
    }

    private static ResponseStatusException duplicateName(Exception cause) {
        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                "A team with that name already exists in this department.",
                cause);
    }

    private static TeamDto toDto(Team team) {
        return new TeamDto(
                team.getId(),
                team.getName(),
                team.getDepartment().getId(),
                team.getDepartment().getName(),
                team.getCreatedAt());
    }
}
