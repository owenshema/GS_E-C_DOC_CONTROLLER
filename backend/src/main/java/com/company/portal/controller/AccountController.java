package com.company.portal.controller;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.company.portal.dto.PasswordChangeRequest;
import com.company.portal.dto.ProfileUpdateRequest;
import com.company.portal.dto.UserDto;
import com.company.portal.service.PortalUserService;

@RestController
@RequestMapping("/api/auth")
public class AccountController {

    private final PortalUserService userService;

    public AccountController(PortalUserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public UserDto currentUser(Authentication authentication) {
        return userService.getByUsername(authentication.getName());
    }

    @PutMapping("/profile")
    public UserDto updateProfile(
            Authentication authentication,
            @Valid @RequestBody ProfileUpdateRequest request) {
        return userService.updateProfile(
                authentication.getName(),
                request.displayName(),
                request.email(),
                request.preferredLanguage());
    }

    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(
            Authentication authentication,
            @Valid @RequestBody PasswordChangeRequest request) {
        userService.changePassword(
                authentication.getName(),
                request.currentPassword(),
                request.newPassword());
        return ResponseEntity.noContent().build();
    }
}
