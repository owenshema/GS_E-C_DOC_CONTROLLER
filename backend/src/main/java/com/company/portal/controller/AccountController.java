package com.company.portal.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.company.portal.dto.PasswordChangeRequest;
import com.company.portal.dto.ProfileUpdateRequest;
import com.company.portal.dto.UserDto;
import com.company.portal.security.SignInSessions;
import com.company.portal.service.PortalUserService;

@RestController
@RequestMapping("/api/auth")
public class AccountController {

    private final PortalUserService userService;
    private final SignInSessions sessions;

    public AccountController(PortalUserService userService, SignInSessions sessions) {
        this.userService = userService;
        this.sessions = sessions;
    }

    /** Signs in with the password, so that later requests only need the cookie. */
    @PostMapping("/session")
    public ResponseEntity<UserDto> signIn(
            Authentication authentication,
            @RequestParam(defaultValue = "false") boolean remember,
            HttpServletRequest request) {
        UserDto user = userService.getByUsername(authentication.getName());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, sessions.start(user.id(), remember, request).toString())
                .body(user);
    }

    @DeleteMapping("/session")
    public ResponseEntity<Void> signOut(HttpServletRequest request) {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, sessions.end(request).toString())
                .build();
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
            @Valid @RequestBody PasswordChangeRequest request,
            HttpServletRequest httpRequest) {
        userService.changePassword(
                authentication.getName(),
                request.currentPassword(),
                request.newPassword());
        sessions.keepAfterPasswordChange(httpRequest);
        return ResponseEntity.noContent().build();
    }
}
