package com.company.portal.security;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.company.portal.entity.PortalUser;
import com.company.portal.repository.PortalUserRepository;

@Service
public class PortalUserDetailsService implements UserDetailsService {

    private final PortalUserRepository userRepository;

    public PortalUserDetailsService(PortalUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        PortalUser portalUser = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found."));
        return User.withUsername(portalUser.getUsername())
                .password(portalUser.getPasswordHash())
                .authorities("ROLE_" + portalUser.getRole().name())
                .disabled(!portalUser.isEnabled())
                .build();
    }
}
