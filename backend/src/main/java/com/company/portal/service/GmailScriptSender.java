package com.company.portal.service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.core.JacksonException;
import tools.jackson.core.json.JsonWriteFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends email through the Google script in scripts/gmail-sender.gs, for hosts such as Render's free plan
 * that block normal email connections.
 */
@Component
public class GmailScriptSender {

    /** Gmail refuses messages above 25 MB, and attachments grow by a third on the way. */
    private static final int MAX_ATTACHMENT_BYTES = 17 * 1024 * 1024;

    private final String address;
    private final MailScriptKey key;
    // Plain ASCII, so the script checks exactly the bytes that were signed.
    private final JsonMapper jsonMapper = JsonMapper.builder().enable(JsonWriteFeature.ESCAPE_NON_ASCII).build();
    // Google answers with a redirect to the result.
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public GmailScriptSender(
            @Value("${portal.mail.script-url:}") String address,
            MailScriptKey key) {
        this.address = address.strip();
        this.key = key;
    }

    public boolean isConfigured() {
        return !address.isEmpty();
    }

    /** Throws an {@link IOException}, never containing the address, when Google did not send the email. */
    public void send(MailService.Email email) throws IOException {
        Map<String, Object> content = new HashMap<>();
        content.put("sentAt", System.currentTimeMillis());
        content.put("recipients", email.recipients());
        content.put("blindCopy", email.blindCopy());
        content.put("fromName", email.fromName());
        content.put("replyTo", email.replyTo());
        content.put("subject", email.subject());
        content.put("text", email.text());
        content.put("html", email.html());
        if (email.attachment() != null) {
            content.put("attachmentName", email.attachmentName());
            content.put("attachment", encode(email));
        }

        String answer;
        try {
            byte[] body = jsonMapper.writeValueAsBytes(content);
            HttpRequest request = HttpRequest.newBuilder(URI.create(address + "?signature=" + key.sign(body)))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
            answer = client.send(request, HttpResponse.BodyHandlers.ofString()).body();
        } catch (IllegalArgumentException exception) {
            throw new IOException("MAIL_SCRIPT_URL is not a web address");
        } catch (GeneralSecurityException exception) {
            throw new IOException("The email could not be signed", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while sending");
        }

        switch (readResult(answer)) {
            case "SENT" -> { }
            case "DAILY_LIMIT" -> throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Today's email limit has been reached. Try again tomorrow.");
            case "NOT_SIGNED" -> throw new IOException(
                    "The Google script refused the signature; its PORTAL_PUBLIC_KEY must match the one in this log");
            case "FAILED" -> throw new IOException("The Google script could not send it; see Executions in the script");
            default -> throw new IOException(
                    "MAIL_SCRIPT_URL did not answer like the script; it must end in /exec and be open to Anyone");
        }
    }

    private static String encode(MailService.Email email) throws IOException {
        try (InputStream input = email.attachment().getInputStream()) {
            byte[] bytes = input.readNBytes(MAX_ATTACHMENT_BYTES + 1);
            if (bytes.length > MAX_ATTACHMENT_BYTES) {
                throw new ResponseStatusException(
                        HttpStatus.PAYLOAD_TOO_LARGE, "Files above 17 MB cannot be sent by email.");
            }
            return Base64.getEncoder().encodeToString(bytes);
        }
    }

    private String readResult(String answer) {
        try {
            return jsonMapper.readTree(answer).path("result").asString("");
        } catch (JacksonException exception) {
            return "";
        }
    }
}
