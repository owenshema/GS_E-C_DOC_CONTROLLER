package com.company.portal.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.company.portal.dto.UserCreateRequest;
import com.company.portal.dto.UserDto;
import com.company.portal.dto.UserEnabledRequest;
import com.company.portal.service.PortalUserService;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final PortalUserService userService;

    public AdminUserController(PortalUserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public List<UserDto> list() {
        return userService.listUsers();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserDto create(@Valid @RequestBody UserCreateRequest request) {
        return userService.createUser(request.email(), request.displayName());
    }

    @PostMapping("/{id}/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@PathVariable UUID id, Authentication authentication) {
        userService.resetPassword(id, authentication.getName());
    }

    @PostMapping("/{id}/invitation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resendInvitation(@PathVariable UUID id) {
        userService.resendInvitation(id);
    }

    @PutMapping("/{id}/enabled")
    public UserDto setEnabled(
            @PathVariable UUID id,
            @Valid @RequestBody UserEnabledRequest request,
            Authentication authentication) {
        return userService.setEnabled(id, request.enabled(), authentication.getName());
    }
}
