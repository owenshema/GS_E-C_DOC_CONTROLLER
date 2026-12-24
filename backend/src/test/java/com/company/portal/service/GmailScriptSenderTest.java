package com.company.portal.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class GmailScriptSenderTest {

    private final AtomicReference<String> received = new AtomicReference<>();
    private final AtomicReference<String> signature = new AtomicReference<>();
    private volatile String answer = "{\"result\":\"SENT\"}";
    private final MailScriptKey key = mock(MailScriptKey.class);
    private HttpServer google;
    private GmailScriptSender sender;

    @BeforeEach
    void startServer() throws Exception {
        when(key.sign(any())).thenAnswer(call -> HexFormat.of().formatHex(call.getArgument(0)));
        google = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        google.createContext("/exec", exchange -> {
            signature.set(exchange.getRequestURI().getQuery());
            received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().set("Location", "/result");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        google.createContext("/result", exchange -> {
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(exchange.getRequestMethod().equals("GET") ? 200 : 405, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        google.start();
        sender = new GmailScriptSender("http://127.0.0.1:" + google.getAddress().getPort() + "/exec ", key);
    }

    @AfterEach
    void stopServer() {
        google.stop(0);
    }

    @Test
    void needsAnAddress() {
        assertTrue(sender.isConfigured());
        assertFalse(new GmailScriptSender(" ", key).isConfigured());
    }

    @Test
    void sendsTheWholeEmail() throws IOException {
        sender.send(email("content".getBytes(StandardCharsets.UTF_8)));

        JsonNode sent = new JsonMapper().readTree(received.get());
        assertEquals("signature=" + HexFormat.of().formatHex(received.get().getBytes(StandardCharsets.UTF_8)), signature.get());
        assertTrue(received.get().chars().allMatch(character -> character < 128));
        assertTrue(sent.path("sentAt").asLong() > 0);
        assertEquals("a@example.com", sent.path("recipients").path(0).asString());
        assertEquals("제목", sent.path("subject").asString());
        assertEquals("Y29udGVudA==", sent.path("attachment").asString());
    }

    @Test
    void reportsEveryFailure() {
        answer = "{\"result\":\"DAILY_LIMIT\"}";
        ResponseStatusException limit = assertThrows(ResponseStatusException.class, () -> sender.send(email(null)));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, limit.getStatusCode());

        for (String failure : List.of("{\"result\":\"NOT_SIGNED\"}", "{\"result\":\"FAILED\"}", "<html>Sign in</html>", "")) {
            answer = failure;
            assertThrows(IOException.class, () -> sender.send(email(null)), failure);
        }
        assertThrows(IOException.class, () -> new GmailScriptSender("not an address", key).send(email(null)));
    }

    @Test
    void refusesAttachmentsGmailWouldReject() {
        byte[] large = new byte[17 * 1024 * 1024 + 1];
        ResponseStatusException refused = assertThrows(ResponseStatusException.class, () -> sender.send(email(large)));
        assertEquals(HttpStatus.CONTENT_TOO_LARGE.value(), refused.getStatusCode().value());
    }

    private static MailService.Email email(byte[] attachment) {
        return new MailService.Email(
                List.of("a@example.com"), false, "Portal", null, "제목", "Text",
                attachment == null ? null : "file.txt",
                attachment == null ? null : new ByteArrayResource(attachment));
    }
}
