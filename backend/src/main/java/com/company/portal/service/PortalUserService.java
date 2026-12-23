package com.company.portal.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.dto.InvitationDto;
import com.company.portal.dto.UserDto;
import com.company.portal.entity.PortalUser;
import com.company.portal.entity.PortalUserRole;
import com.company.portal.repository.PortalUserRepository;
import com.company.portal.validation.EmailAddresses;

@Service
public class PortalUserService {

    private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;
    private static final int TEMPORARY_PASSWORD_LENGTH = 16;
    // Characters that are easy to confuse, such as 0/O and 1/l/I, are left out.
    private static final String TEMPORARY_PASSWORD_CHARACTERS =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final Duration INVITATION_LIFETIME = Duration.ofHours(72);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final PortalUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;
    private final String portalUrl;

    public PortalUserService(
            PortalUserRepository userRepository,
            PasswordEncoder passwordEncoder,
            MailService mailService,
            @Value("${portal.base-url}") String portalUrl) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
        this.portalUrl = portalUrl;
    }

    @Transactional(readOnly = true)
    public UserDto getByUsername(String username) {
        return userRepository.findByUsernameIgnoreCase(username)
                .map(PortalUserService::toDto)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User account not found."));
    }

    @Transactional
    public UserDto updateProfile(
            String username,
            String submittedDisplayName,
            String submittedEmail,
            String preferredLanguage) {
        PortalUser user = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User account not found."));
        String displayName = submittedDisplayName == null ? "" : submittedDisplayName.trim();
        String email = EmailAddresses.normalize(submittedEmail);
        if (displayName.isBlank()
                || displayName.length() > 80
                || displayName.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Display names must be 1 to 80 characters.");
        }
        if (preferredLanguage == null
                || (!preferredLanguage.equals("en") && !preferredLanguage.equals("ko"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose English or Korean.");
        }
        if (!email.isEmpty() && !email.equalsIgnoreCase(user.getUsername())) {
            adoptEmailUsername(user, email);
        }
        user.updateProfile(displayName, preferredLanguage);
        return toDto(user);
    }

    @Transactional(readOnly = true)
    public List<UserDto> listUsers() {
        return userRepository.findAllByOrderByCreatedAtAsc().stream()
                .map(PortalUserService::toDto)
                .toList();
    }

    /**
     * Creates an account and emails its owner a link to create their own password. If the email cannot be
     * sent the account is rolled back, because the link is not shown to anyone else.
     */
    @Transactional
    public UserDto createUser(String submittedEmail, String submittedDisplayName) {
        mailService.requireConfigured();
        // Nobody knows this password; it only keeps the account closed until the invitation is accepted.
        PortalUser user = create(submittedEmail, submittedDisplayName, generatePassword(), PortalUserRole.USER);
        sendInvitation(user);
        return toDto(user);
    }

    /** Emails a new link. The previous one stops working. */
    @Transactional
    public void resendInvitation(UUID id) {
        mailService.requireConfigured();
        PortalUser user = requireUser(id);
        requireEnabled(user);
        if (!user.isInvitePending()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This user has already created a password.");
        }
        sendInvitation(user);
    }

    @Transactional(readOnly = true)
    public InvitationDto getInvitation(String token) {
        PortalUser user = requireInvitation(token);
        return new InvitationDto(user.getUsername(), user.getDisplayName());
    }

    @Transactional
    public void acceptInvitation(String token, String password) {
        PortalUser user = requireInvitation(token);
        validatePassword(password);
        user.changePassword(passwordEncoder.encode(password));
    }

    /** Disabled accounts are refused from their next request and are left out of new notifications. */
    @Transactional
    public UserDto setEnabled(UUID id, boolean enabled, String adminUsername) {
        PortalUser user = requireUser(id);
        // This also guarantees that at least one working admin account always remains.
        if (!enabled && user.getUsername().equalsIgnoreCase(adminUsername)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot disable your own account.");
        }
        user.setEnabled(enabled);
        return toDto(user);
    }

    private void sendInvitation(PortalUser user) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        user.invite(hashToken(token), Instant.now().plus(INVITATION_LIFETIME));
        userRepository.flush();
        // After "#", so the browser never sends the code as part of the page address.
        String link = portalUrl.replaceAll("/+$", "") + "/#invite=" + token;
        send(user, "Create your GS E&C Document Portal password", new EmailTemplate(
                "Welcome to the GS E&C Document Portal",
                user.getDisplayName(),
                List.of("An administrator has created an account for you on the GS E&C Document Portal, the shared "
                        + "workspace for project documents. To get started, please create your password."),
                details("Your username", user.getUsername()),
                "Create your password",
                link,
                List.of("This link works once and expires in " + INVITATION_LIFETIME.toHours()
                                + " hours. If it has expired, ask your administrator to send a new one.",
                        "Keep this email private. If you were not expecting it, you can ignore it.")));
    }

    private PortalUser requireInvitation(String token) {
        return userRepository.findByInviteTokenHash(hashToken(token))
                .filter(PortalUser::canAcceptInvite)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.GONE,
                        "This invitation link has expired or was already used. "
                                + "Ask your administrator to send a new one."));
    }

    private PortalUser requireUser(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User account not found."));
    }

    private static void requireEnabled(PortalUser user) {
        if (!user.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enable this account first.");
        }
    }

    private static String hashToken(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static Map<String, String> details(String... labelsAndValues) {
        Map<String, String> details = new LinkedHashMap<>();
        for (int index = 0; index < labelsAndValues.length; index += 2) {
            details.put(labelsAndValues[index], labelsAndValues[index + 1]);
        }
        return details;
    }

    private void send(PortalUser user, String subject, EmailTemplate template) {
        mailService.send(new MailService.Email(
                List.of(user.getUsername()),
                false,
                "GS E&C Document Portal",
                null,
                subject,
                template.text(),
                template.html(),
                null,
                null));
    }

    /**
     * Replaces a user's password with a generated one and emails it to them. If the email cannot be sent
     * the change is rolled back, so the old password keeps working.
     */
    @Transactional
    public void resetPassword(UUID id, String adminUsername) {
        mailService.requireConfigured();
        PortalUser user = requireUser(id);
        if (user.getUsername().equalsIgnoreCase(adminUsername)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Change your own password in Settings.");
        }
        if (!EmailAddresses.isValid(user.getUsername())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "This account has no email address, so a password cannot be sent.");
        }
        requireEnabled(user);
        if (user.isInvitePending()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "This user has not created a password yet. Resend the invitation instead.");
        }
        String password = generatePassword();
        user.changePassword(passwordEncoder.encode(password));
        userRepository.flush();
        send(user, "Your GS E&C Document Portal password was reset", new EmailTemplate(
                "Your password was reset",
                user.getDisplayName(),
                List.of("An administrator has reset your password for the GS E&C Document Portal. "
                        + "Your old password no longer works. Sign in with the temporary password below."),
                details("Username", user.getUsername(), "Temporary password", password),
                "Sign in to the portal",
                portalUrl,
                List.of("Please change this password in Settings after you sign in.")));
    }

    @Transactional
    public void ensureBootstrapAdmin(String username, String password) {
        if (userRepository.existsByRole(PortalUserRole.ADMIN)) {
            return;
        }
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "Configure PORTAL_ADMIN_USERNAME and PORTAL_ADMIN_PASSWORD to bootstrap the first admin account.");
        }
        create(username, null, password, PortalUserRole.ADMIN);
    }

    @Transactional
    public void changePassword(String username, String currentPassword, String newPassword) {
        PortalUser user = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User account not found."));
        if (currentPassword == null
                || currentPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES
                || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect.");
        }
        validatePassword(newPassword);
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a password different from the current password.");
        }
        user.changePassword(passwordEncoder.encode(newPassword));
    }

    /** Lets an account that predates email usernames switch to one, once. */
    private void adoptEmailUsername(PortalUser user, String email) {
        if (EmailAddresses.isValid(EmailAddresses.normalize(user.getUsername()))) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Your email is your username and cannot be changed here.");
        }
        requireValidEmail(email);
        if (userRepository.existsByUsernameIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A user with that email already exists.");
        }
        user.switchToEmailUsername(email);
    }

    private static void requireValidEmail(String email) {
        if (!EmailAddresses.isValid(email)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid email address.");
        }
    }

    private static String generatePassword() {
        StringBuilder password = new StringBuilder(TEMPORARY_PASSWORD_LENGTH);
        for (int index = 0; index < TEMPORARY_PASSWORD_LENGTH; index++) {
            password.append(TEMPORARY_PASSWORD_CHARACTERS.charAt(
                    RANDOM.nextInt(TEMPORARY_PASSWORD_CHARACTERS.length())));
        }
        return password.toString();
    }

    private PortalUser create(
            String submittedEmail, String submittedDisplayName, String password, PortalUserRole role) {
        String username = EmailAddresses.normalize(submittedEmail);
        requireValidEmail(username);
        String displayName = submittedDisplayName == null ? "" : submittedDisplayName.trim();
        if (displayName.isEmpty()) {
            String localPart = username.substring(0, username.indexOf('@'));
            displayName = localPart.substring(0, Math.min(80, localPart.length()));
        }
        if (displayName.length() > 80 || displayName.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Display names must be 1 to 80 characters.");
        }
        validatePassword(password);
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A user with that email already exists.");
        }

        try {
            return userRepository.saveAndFlush(new PortalUser(
                    username,
                    displayName,
                    passwordEncoder.encode(password),
                    role));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A user with that email already exists.", exception);
        }
    }

    private static void validatePassword(String password) {
        if (password == null
                || password.length() < 12
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Passwords must be at least 12 characters and no more than 72 UTF-8 bytes.");
        }
    }

    private static UserDto toDto(PortalUser user) {
        return new UserDto(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getEmail(),
                user.getPreferredLanguage(),
                user.getRole().name(),
                user.isEnabled(),
                user.isInvitePending(),
                user.getCreatedAt(),
                user.getPasswordChangedAt());
    }
}
