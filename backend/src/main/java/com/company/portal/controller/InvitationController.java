package com.company.portal.controller;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.company.portal.dto.InvitationAcceptRequest;
import com.company.portal.dto.InvitationDto;
import com.company.portal.dto.InvitationLookupRequest;
import com.company.portal.service.PortalUserService;

/** Used before sign-in, by people holding the link from their invitation email. */
@RestController
@RequestMapping("/api/invitations")
public class InvitationController {

    private final PortalUserService userService;

    public InvitationController(PortalUserService userService) {
        this.userService = userService;
    }

    /** A POST so that the code stays out of addresses and server logs. */
    @PostMapping("/lookup")
    public InvitationDto lookup(@Valid @RequestBody InvitationLookupRequest request) {
        return userService.getInvitation(request.token());
    }

    @PostMapping("/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void accept(@Valid @RequestBody InvitationAcceptRequest request) {
        userService.acceptInvitation(request.token(), request.password());
    }
}
