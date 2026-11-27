package com.eksad.timesheet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SwaggerUiIntegrationTests {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final List<String> EXPECTED_PATHS = List.of(
            "/auth/login:",
            "/auth/logout:",
            "/me:",
            "/users:",
            "/users/{id}:",
            "/projects:",
            "/projects/{id}:",
            "/timesheets:",
            "/timesheets/{id}:",
            "/reports/timesheets:"
    );

    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @LocalServerPort
    private int port;

    @Test
    void swaggerUiIsAvailableWithoutAuthentication() throws Exception {
        HttpResponse<String> response = get("/api/swagger-ui.html");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("swagger-ui"));
    }

    @Test
    void swaggerUiUsesTheCheckedInOpenApiContract() throws Exception {
        HttpResponse<String> configResponse = get("/api/v3/api-docs/swagger-config");
        assertEquals(200, configResponse.statusCode());

        JsonNode config = OBJECT_MAPPER.readTree(configResponse.body());
        assertEquals("/api/openapi.yaml", config.path("url").asText());

        HttpResponse<String> contractResponse = get("/api/openapi.yaml");
        assertEquals(200, contractResponse.statusCode());
        for (String expectedPath : EXPECTED_PATHS) {
            assertTrue(contractResponse.body().contains(expectedPath), "Missing OpenAPI path " + expectedPath);
        }
    }

    private HttpResponse<String> get(String path) throws Exception {
        return httpClient.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }
}
