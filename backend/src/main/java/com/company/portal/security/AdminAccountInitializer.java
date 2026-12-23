package com.company.portal.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.company.portal.service.PortalUserService;

@Component
public class AdminAccountInitializer implements ApplicationRunner {

    private final PortalUserService userService;
    private final String username;
    private final String password;

    public AdminAccountInitializer(
            PortalUserService userService,
            @Value("${portal.admin.username:}") String username,
            @Value("${portal.admin.password:}") String password) {
        this.userService = userService;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        userService.ensureBootstrapAdmin(username, password);
    }
}
