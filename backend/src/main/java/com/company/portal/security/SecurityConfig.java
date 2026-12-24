package com.company.portal.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SignInSessions sessions) throws Exception {
        // Without the usual WWW-Authenticate header, which makes browsers open their own password window.
        AuthenticationEntryPoint notSignedIn = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/api/health").permitAll()
                        // The portal page itself, when the backend serves it (see Dockerfile.render).
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/gs-ec-logo.png",
                                "/manifest.json", "/sw.js", "/offline.html", "/icons/**")
                        .permitAll()
                        // For invited people who have no password yet; the emailed code is checked instead.
                        .requestMatchers(HttpMethod.POST, "/api/invitations/lookup", "/api/invitations/accept")
                        .permitAll()
                        // Signing out also works after the session has expired.
                        .requestMatchers(HttpMethod.DELETE, "/api/auth/session").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/departments", "/api/teams")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/folders/**", "/api/departments/**", "/api/teams/**")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/departments/**", "/api/teams/**")
                        .hasRole("ADMIN")
                        .anyRequest().authenticated())
                .httpBasic(basic -> basic.authenticationEntryPoint(notSignedIn))
                .exceptionHandling(errors -> errors.authenticationEntryPoint(notSignedIn))
                .addFilterBefore(new SignInLimitFilter(), BasicAuthenticationFilter.class)
                .addFilterBefore(new SignInSessionFilter(sessions), BasicAuthenticationFilter.class)
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new CachingPasswordEncoder(new BCryptPasswordEncoder());
    }
}
