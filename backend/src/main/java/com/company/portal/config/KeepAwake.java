package com.company.portal.config;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Visits the portal's own public address, because Render's free plan puts a service to sleep after
 * 15 minutes without visitors. Off unless PORTAL_KEEP_AWAKE=true; the interval must stay below 15 minutes.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "portal.keep-awake.enabled", havingValue = "true")
public class KeepAwake {

    private static final Logger log = LoggerFactory.getLogger(KeepAwake.class);

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    private final URI address;

    public KeepAwake(@Value("${portal.base-url}") String baseUrl) {
        this.address = URI.create(baseUrl.replaceAll("/+$", "") + "/api/health");
    }

    @Scheduled(initialDelayString = "${portal.keep-awake.interval}", fixedRateString = "${portal.keep-awake.interval}")
    public void visit() {
        HttpRequest request = HttpRequest.newBuilder(address).timeout(Duration.ofSeconds(60)).GET().build();
        try {
            int status = client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            log.info("Keep-awake visit to {} returned {}", address, status);
        } catch (IOException exception) {
            log.warn("Keep-awake visit to {} failed: {}", address, exception.toString());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
