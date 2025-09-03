package com.example.demo.mock;

import com.example.demo.model.FinalQueryRequest;
import com.example.demo.model.RegisterRequest;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/mock")
public class MockController {
    private final ObjectMapper objectMapper = new ObjectMapper();

    // Simulate the /generateWebhook endpoint
    @PostMapping("/generateWebhook/JAVA")
    public ResponseEntity<ObjectNode> generateWebhook(@RequestBody RegisterRequest request) {
        ObjectNode response = objectMapper.createObjectNode();
        response.put("webhook", "http://localhost:8081/mock/testWebhook/JAVA");
        response.put("accessToken", "mock-token-123");
        return ResponseEntity.ok(response);
    }

    // Simulate the /testWebhook endpoint
    @PostMapping("/testWebhook/JAVA")
    public ResponseEntity<ObjectNode> testWebhook(@RequestBody FinalQueryRequest finalQueryRequest,
                                                  @RequestHeader(value = "Authorization", required = false) String authHeader) {
        ObjectNode response = objectMapper.createObjectNode();
        response.put("status", "success");
        response.put("message", "Query received successfully");
        response.put("query", finalQueryRequest.getFinalQuery());
        response.put("auth", authHeader != null ? authHeader : "none");
        return ResponseEntity.ok(response);
    }
}
