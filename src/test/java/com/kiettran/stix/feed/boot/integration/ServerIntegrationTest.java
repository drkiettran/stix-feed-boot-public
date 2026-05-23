package com.kiettran.stix.feed.boot.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.apache.kafka.clients.producer.RecordMetadata;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kiettran.stix.feed.boot.kafka.IndicatorPublisher;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

/**
 * End-to-end tests against the live Spring context.
 *
 * Mirrors raw's ServerIntegrationTest. Same scenarios, same assertions —
 * only the boot mechanics differ. We replace IndicatorPublisher with a mock
 * via @TestConfiguration so we don't need a running Kafka.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ServerIntegrationTest {

    @MockBean
    private IndicatorPublisher mockPublisher;
    @Autowired private TestRestTemplate rest;
    @Autowired private ObjectMapper json;

    @Value("${local.server.port}") private int port;

    private String analystToken;
    private String readerToken;

    @BeforeEach
    void setup() throws Exception {
        if (rest.getRestTemplate().getRequestFactory() instanceof SimpleClientHttpRequestFactory f) {
            f.setOutputStreaming(false);
        }
        when(mockPublisher.publish(any(), anyString())).thenReturn(mock(RecordMetadata.class));
        when(mockPublisher.publish(any(), org.mockito.ArgumentMatchers.isNull())).thenReturn(mock(RecordMetadata.class));
        when(mockPublisher.isHealthy()).thenReturn(true);
        analystToken = fetchToken("analyst", "analyst-pass");
        readerToken  = fetchToken("reader",  "reader-pass");
    }
    
    private String fetchToken(String user, String pass) throws Exception {
        Map<String, String> body = new HashMap<>();
        body.put("username", user);
        body.put("password", pass);
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> r = rest.exchange("/api/v1/auth/token",
            HttpMethod.POST, new HttpEntity<>(body, h), String.class);
        if (r.getStatusCode().value() != 200) {
            throw new IllegalStateException("token fetch failed: " + r.getStatusCode() + " " + r.getBody());
        }
        return json.readTree(r.getBody()).get("access_token").asText();
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.setBearerAuth(token);
        return h;
    }

    private String validIndicatorJson(String id) {
        String now = OffsetDateTime.now().toString();
        return """
            {
              "type": "indicator",
              "spec_version": "2.1",
              "id": "%s",
              "created": "%s",
              "modified": "%s",
              "name": "integration-test indicator",
              "indicator_types": ["malicious-activity"],
              "pattern": "[ipv4-addr:value = '203.0.113.1']",
              "pattern_type": "stix",
              "valid_from": "%s",
              "labels": ["integration"],
              "confidence": 80
            }
            """.formatted(id, now, now, now);
    }

    private String freshId() { return "indicator--" + UUID.randomUUID(); }

    // ────────────────────────── tests ──────────────────────────

    @Test
    @DisplayName("GET /health returns 200")
    void healthOk() {
        ResponseEntity<String> r = rest.getForEntity("/health", String.class);
        assertEquals(200, r.getStatusCode().value());
        assertTrue(r.getBody().contains("\"status\":\"UP\""));
    }

    @Test
    @DisplayName("GET /ready returns 200")
    void readyOk() {
        ResponseEntity<String> r = rest.getForEntity("/ready", String.class);
        assertEquals(200, r.getStatusCode().value());
        assertTrue(r.getBody().contains("\"status\":\"READY\""));
    }

    @Test
    @DisplayName("Token mint succeeds for analyst credentials")
    void authValid() throws Exception {
        Map<String, String> body = new HashMap<>();
        body.put("username", "analyst");
        body.put("password", "analyst-pass");
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> r = rest.exchange("/api/v1/auth/token",
            HttpMethod.POST, new HttpEntity<>(body, h), String.class);
        assertEquals(200, r.getStatusCode().value());
        JsonNode tree = json.readTree(r.getBody());
        assertNotNull(tree.get("access_token"));
        assertEquals("Bearer", tree.get("token_type").asText());
    }

    @Test
    @DisplayName("Token mint returns 401 for wrong password")
    void authInvalid() {
        Map<String, String> body = Map.of("username", "analyst", "password", "WRONG");
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> r = rest.exchange("/api/v1/auth/token",
            HttpMethod.POST, new HttpEntity<>(body, h), String.class);
        assertEquals(401, r.getStatusCode().value());
    }

    @Test
    @DisplayName("POST indicator without token returns 401")
    void postNoToken() {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<String> req = new HttpEntity<>(validIndicatorJson(freshId()), h);
        ResponseEntity<String> r = rest.postForEntity("/api/v1/indicators", req, String.class);
        assertEquals(401, r.getStatusCode().value());
    }

    @Test
    @DisplayName("POST indicator as reader returns 403")
    void postWrongRole() {
        HttpEntity<String> req = new HttpEntity<>(validIndicatorJson(freshId()), authHeaders(readerToken));
        ResponseEntity<String> r = rest.postForEntity("/api/v1/indicators", req, String.class);
        assertEquals(403, r.getStatusCode().value());
    }

    @Test
    @DisplayName("POST valid indicator as analyst returns 201")
    void postCreated() {
        String id = freshId();
        HttpEntity<String> req = new HttpEntity<>(validIndicatorJson(id), authHeaders(analystToken));
        ResponseEntity<String> r = rest.postForEntity("/api/v1/indicators", req, String.class);
        assertEquals(201, r.getStatusCode().value(), "body=" + r.getBody());
        assertTrue(r.getBody().contains(id));
    }

    @Test
    @DisplayName("Duplicate POST returns 409")
    void postConflict() {
        String id = freshId();
        HttpEntity<String> req = new HttpEntity<>(validIndicatorJson(id), authHeaders(analystToken));
        ResponseEntity<String> first  = rest.postForEntity("/api/v1/indicators", req, String.class);
        ResponseEntity<String> second = rest.postForEntity("/api/v1/indicators", req, String.class);
        assertEquals(201, first.getStatusCode().value());
        assertEquals(409, second.getStatusCode().value());
    }

    @Test
    @DisplayName("Validation failure returns 400 with details")
    void postValidationError() throws Exception {
        String body = """
            {
              "type": "malware",
              "spec_version": "2.0",
              "id": "indicator--bad",
              "created": "2026-05-05T14:00:00.000Z",
              "modified": "2026-05-05T14:00:00.000Z",
              "pattern": "",
              "pattern_type": "stix",
              "valid_from": "2026-05-05T14:00:00.000Z",
              "valid_until": "2026-04-05T14:00:00.000Z",
              "confidence": 200
            }
            """;
        HttpEntity<String> req = new HttpEntity<>(body, authHeaders(analystToken));
        ResponseEntity<String> r = rest.postForEntity("/api/v1/indicators", req, String.class);
        assertEquals(400, r.getStatusCode().value());
        JsonNode root = json.readTree(r.getBody());
        assertEquals("validation_failed", root.get("error").asText());
        assertTrue(root.get("details").size() >= 3);
    }

    @Test
    @DisplayName("GET unknown id returns 404")
    void getNotFound() {
        HttpEntity<Void> req = new HttpEntity<>(authHeaders(analystToken));
        ResponseEntity<String> r = rest.exchange(
            "/api/v1/indicators/indicator--00000000-0000-0000-0000-000000000000",
            HttpMethod.GET, req, String.class);
        assertEquals(404, r.getStatusCode().value());
    }

    @Test
    @DisplayName("Trace id header set on every response")
    void traceIdHeader() {
        ResponseEntity<String> r = rest.getForEntity("/health", String.class);
        assertNotNull(r.getHeaders().getFirst("X-Trace-Id"));
    }
}
