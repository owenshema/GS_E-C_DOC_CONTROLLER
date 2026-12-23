package com.company.portal.service;

import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.dto.DepartmentDto;
import com.company.portal.entity.Department;
import com.company.portal.repository.DepartmentRepository;
import com.company.portal.repository.TeamRepository;

@Service
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final TeamRepository teamRepository;

    public DepartmentService(
            DepartmentRepository departmentRepository,
            TeamRepository teamRepository) {
        this.departmentRepository = departmentRepository;
        this.teamRepository = teamRepository;
    }

    @Transactional(readOnly = true)
    public List<DepartmentDto> list() {
        return departmentRepository.findAllByOrderByNameAsc().stream()
                .map(DepartmentService::toDto)
                .toList();
    }

    @Transactional
    public DepartmentDto create(String submittedName) {
        String name = normalizeName(submittedName);
        if (departmentRepository.existsByNameIgnoreCase(name)) {
            throw duplicateName();
        }
        try {
            return toDto(departmentRepository.saveAndFlush(new Department(name)));
        } catch (DataIntegrityViolationException exception) {
            throw duplicateName(exception);
        }
    }

    @Transactional
    public DepartmentDto update(UUID id, String submittedName) {
        String name = normalizeName(submittedName);
        Department department = findDepartment(id);
        if (departmentRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw duplicateName();
        }
        department.rename(name);
        try {
            return toDto(departmentRepository.saveAndFlush(department));
        } catch (DataIntegrityViolationException exception) {
            throw duplicateName(exception);
        }
    }

    @Transactional
    public void delete(UUID id) {
        Department department = findDepartment(id);
        if (teamRepository.existsByDepartment_Id(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Move or delete this department's teams before deleting it.");
        }
        departmentRepository.delete(department);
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
        return new ResponseStatusException(HttpStatus.CONFLICT, "A department with that name already exists.");
    }

    private static ResponseStatusException duplicateName(Exception cause) {
        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                "A department with that name already exists.",
                cause);
    }

    private static DepartmentDto toDto(Department department) {
        return new DepartmentDto(department.getId(), department.getName(), department.getCreatedAt());
    }
}
