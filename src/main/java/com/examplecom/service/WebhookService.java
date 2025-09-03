package com.example.demo.service;

import com.example.demo.model.FinalQueryRequest;
import com.example.demo.model.RegisterRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class WebhookService {
    private static final Logger log = LoggerFactory.getLogger(WebhookService.class);

    private final RestTemplate restTemplate;
    private final Environment env;
    private final ObjectMapper objectMapper;

    public WebhookService(RestTemplate restTemplate, Environment env, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.env = env;
        this.objectMapper = objectMapper;
    }

    public void startProcess() {
        String generateUrl = env.getProperty("app.generate-url");
        String submitUrlFallback = env.getProperty("app.submit-url");
        String name = env.getProperty("app.name");
        String regNo = env.getProperty("app.regNo");
        String email = env.getProperty("app.email");
        String finalQuery = env.getProperty("app.final-query");

        log.info("Starting registration for {} / {}", name, regNo);

        RegisterRequest registerRequest = new RegisterRequest(name, regNo, email);

        // try up to 3 times
        JsonNode registerResponseNode = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                ResponseEntity<JsonNode> resp = restTemplate.postForEntity(generateUrl, registerRequest, JsonNode.class);
                if (resp.getStatusCode().is2xxSuccessful() && resp.getBody() != null) {
                    registerResponseNode = resp.getBody();
                    break;
                } else {
                    log.warn("Register attempt {} returned status {}", attempt, resp.getStatusCode());
                }
            } catch (Exception ex) {
                log.warn("Register attempt {} failed: {}", attempt, ex.toString());
            }
            try { Thread.sleep(1000L * attempt); } catch (InterruptedException ignored) {}
        }

        if (registerResponseNode == null) {
            log.error("Failed to register after retries. Exiting startup flow.");
            return;
        }

        // Extract webhook url and token (try multiple common keys)
        String webhookUrl = textFromPossiblePaths(registerResponseNode, "webhook", "webhookUrl", "webhook_url", "url");
        String accessToken = textFromPossiblePaths(registerResponseNode, "accessToken", "access_token", "token");

        if (webhookUrl == null || webhookUrl.isBlank()) {
            log.error("Webhook URL not found in register response: {}", registerResponseNode.toString());
            return;
        }
        if (accessToken == null || accessToken.isBlank()) {
            log.warn("Access token not found in response. Will try submitting without token.");
        }

        log.info("Received webhook: {}", webhookUrl);
        log.info("Received access token: {}", (accessToken != null ? "[REDACTED]" : "none"));

        // Which question (based on regNo last two digits)
        try {
            String lastTwo = regNo.length() >= 2 ? regNo.substring(regNo.length() - 2) : regNo;
            int val = Integer.parseInt(lastTwo);
            boolean isOdd = (val % 2) == 1;
            log.info("RegNo last two digits = {} -> Assigned {}", lastTwo, (isOdd ? "Question 1 (odd)" : "Question 2 (even)"));
        } catch (Exception ex) {
            log.warn("Could not parse last two digits of regNo '{}': {}", regNo, ex.getMessage());
        }

        // Prepare final submission body
        FinalQueryRequest finalBody = new FinalQueryRequest(finalQuery);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (accessToken != null && !accessToken.isBlank()) {
            // ensure 'Bearer ' prefix if not present
            String auth = accessToken.trim();
            if (!auth.toLowerCase().startsWith("bearer ")) {
                auth = "Bearer " + auth;
            }
            headers.set("Authorization", auth);
        }

        HttpEntity<FinalQueryRequest> requestEntity = new HttpEntity<>(finalBody, headers);

        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                ResponseEntity<String> submitResp = restTemplate.exchange(webhookUrl, HttpMethod.POST, requestEntity, String.class);
                log.info("Submit response (status={}): {}", submitResp.getStatusCodeValue(), submitResp.getBody());
                break;
            } catch (Exception ex) {
                log.warn("Submit attempt {} failed: {}", attempt, ex.toString());
                try { Thread.sleep(1000L * attempt); } catch (InterruptedException ignored) {}
            }
        }
    }

    private String textFromPossiblePaths(JsonNode node, String... keys) {
        for (String k : keys) {
            JsonNode found = node.path(k);
            if (!found.isMissingNode() && !found.asText().isBlank()) return found.asText();
        }
        return null;
    }
}
