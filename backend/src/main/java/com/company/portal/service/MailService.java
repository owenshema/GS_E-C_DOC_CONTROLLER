package com.company.portal.service;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;

import jakarta.mail.MessagingException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MailService {

    private static final Logger LOGGER = LoggerFactory.getLogger(MailService.class);

    private final GmailScriptSender scriptSender;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String host;
    private final String fromAddress;
    private final boolean missingPassword;

    public MailService(
            GmailScriptSender scriptSender,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.host:}") String host,
            @Value("${portal.mail.from:}") String fromAddress,
            @Value("${spring.mail.properties.mail.smtp.auth:true}") boolean authenticated,
            @Value("${spring.mail.password:}") String password) {
        this.scriptSender = scriptSender;
        this.mailSenderProvider = mailSenderProvider;
        this.host = host;
        this.fromAddress = fromAddress;
        this.missingPassword = authenticated && password.isBlank();
    }

    public boolean isConfigured() {
        return scriptSender.isConfigured()
                || (!host.isBlank() && !fromAddress.isBlank() && !missingPassword);
    }

    public void requireConfigured() {
        if (!isConfigured()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Email is not set up yet. Set MAIL_HOST, MAIL_USERNAME, MAIL_PASSWORD and MAIL_FROM in .env, "
                            + "then restart the backend.");
        }
    }

    /** Sends one email, or throws a {@link ResponseStatusException} that is safe to show to the user. */
    public void send(Email email) {
        requireConfigured();
        if (scriptSender.isConfigured()) {
            sendWithScript(email);
            return;
        }
        try {
            JavaMailSender mailSender = mailSenderProvider.getObject();
            var message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    message, email.attachment() != null || email.html() != null, StandardCharsets.UTF_8.name());
            helper.setFrom(fromAddress, email.fromName());
            String[] recipients = email.recipients().toArray(String[]::new);
            if (email.blindCopy()) {
                helper.setBcc(recipients);
            } else {
                helper.setTo(recipients);
            }
            if (email.replyTo() != null) {
                helper.setReplyTo(email.replyTo());
            }
            helper.setSubject(email.subject());
            if (email.html() == null) {
                helper.setText(email.text(), false);
            } else {
                helper.setText(email.text(), email.html());
            }
            if (email.attachment() != null) {
                helper.addAttachment(email.attachmentName(), email.attachment());
            }
            mailSender.send(message);
        } catch (MessagingException | UnsupportedEncodingException | MailException exception) {
            LOGGER.warn("Email could not be sent: {}", exception.getMessage());
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "The email could not be sent. Check the address and the mail settings in .env.",
                    exception);
        }
    }

    private void sendWithScript(Email email) {
        try {
            scriptSender.send(email);
        } catch (IOException exception) {
            LOGGER.warn("Email could not be sent through Gmail: {}", exception.toString());
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "The email could not be sent. Ask your administrator to check the portal's email settings.",
                    exception);
        }
    }

    public record Email(
            Collection<String> recipients,
            boolean blindCopy,
            String fromName,
            String replyTo,
            String subject,
            String text,
            String html,
            String attachmentName,
            Resource attachment) {

        /** A plain text email. */
        public Email(
                Collection<String> recipients,
                boolean blindCopy,
                String fromName,
                String replyTo,
                String subject,
                String text,
                String attachmentName,
                Resource attachment) {
            this(recipients, blindCopy, fromName, replyTo, subject, text, null, attachmentName, attachment);
        }
    }
}
