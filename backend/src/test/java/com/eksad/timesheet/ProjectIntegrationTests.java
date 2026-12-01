package com.eksad.timesheet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProjectIntegrationTests {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String INACTIVE_PROJECT_CODE = "ENGINEERING";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> createdProjectIds = new ArrayList<>();

    @AfterEach
    void cleanUpProjectChanges() {
        jdbcTemplate.update("UPDATE projects SET active = TRUE WHERE code = ?", INACTIVE_PROJECT_CODE);
        for (Long projectId : createdProjectIds) {
            jdbcTemplate.update("DELETE FROM timesheets WHERE project_id = ?", projectId);
            jdbcTemplate.update("DELETE FROM projects WHERE id = ?", projectId);
        }
        createdProjectIds.clear();
    }

    @Test
    void authenticatedUsersReceiveOnlyActiveProjects() throws Exception {
        long inactiveProjectId = Objects.requireNonNull(jdbcTemplate.queryForObject(
                "SELECT id FROM projects WHERE code = ?",
                Long.class,
                INACTIVE_PROJECT_CODE
        ));
        jdbcTemplate.update("UPDATE projects SET active = FALSE WHERE id = ?", inactiveProjectId);

        assertEquals(401, get(newClient(), "/api/projects").statusCode());
        assertProjectsExcludeInactive(loggedInClient("user1@example.test", "User123!"), inactiveProjectId);
        assertProjectsExcludeInactive(loggedInClient("admin@example.test", "Admin123!"), inactiveProjectId);
    }

    @Test
    void seededProjectCatalogContainsTheRequestedActiveProjects() throws Exception {
        HttpResponse<String> response = get(loggedInClient("user1@example.test", "User123!"), "/api/projects");
        JsonNode projects = OBJECT_MAPPER.readTree(response.body());

        assertEquals(200, response.statusCode());
        assertEquals(
                List.of("Administration", "Data Analytics", "Engineering", "Product Operations"),
                projects.findValuesAsText("name")
        );
        assertEquals(4, projects.size());
    }

    @Test
    void adminCanCreateUpdateAndDeactivateProjectWithoutDeletingHistory() throws Exception {
        HttpClient adminClient = loggedInClient("admin@example.test", "Admin123!");
        String code = uniqueCode("CUSTOM");
        String updatedCode = uniqueCode("UPDATED");
        HttpResponse<String> createResponse = post(adminClient, "/api/projects", Map.of(
                "code", code.toLowerCase(),
                "name", "Customer Success"
        ));

        assertEquals(201, createResponse.statusCode());
        JsonNode createdProject = OBJECT_MAPPER.readTree(createResponse.body());
        long projectId = createdProject.get("id").asLong();
        createdProjectIds.add(projectId);
        assertEquals(code, createdProject.get("code").asText());

        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE email = ?",
                Long.class,
                "user1@example.test"
        );
        jdbcTemplate.update(
                """
                INSERT INTO timesheets (user_id, project_id, work_date, activity, duration_minutes)
                VALUES (?, ?, ?, ?, ?)
                """,
                userId,
                projectId,
                LocalDate.of(2026, 11, 25),
                "Project history",
                20
        );

        HttpResponse<String> updateResponse = put(adminClient, "/api/projects/" + projectId, Map.of(
                "code", updatedCode,
                "name", "Customer Operations"
        ));
        assertEquals(200, updateResponse.statusCode());
        JsonNode updatedProject = OBJECT_MAPPER.readTree(updateResponse.body());
        assertEquals(updatedCode, updatedProject.get("code").asText());
        assertEquals("Customer Operations", updatedProject.get("name").asText());

        HttpResponse<String> deleteResponse = delete(adminClient, "/api/projects/" + projectId);
        assertEquals(204, deleteResponse.statusCode());
        assertFalse(Objects.requireNonNull(jdbcTemplate.queryForObject(
                "SELECT active FROM projects WHERE id = ?",
                Boolean.class,
                projectId
        )));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM timesheets WHERE project_id = ?",
                Integer.class,
                projectId
        ));
        assertProjectsExcludeInactive(adminClient, projectId);
    }

    @Test
    void onlyAdminCanCreateUpdateOrDeactivateProjects() throws Exception {
        HttpClient userClient = loggedInClient("user1@example.test", "User123!");
        long projectId = Objects.requireNonNull(jdbcTemplate.queryForObject(
                "SELECT id FROM projects WHERE code = ?",
                Long.class,
                "ENGINEERING"
        ));

        assertEquals(403, post(userClient, "/api/projects", Map.of(
                "code", uniqueCode("USER"),
                "name", "Forbidden Project"
        )).statusCode());
        assertEquals(403, put(userClient, "/api/projects/" + projectId, Map.of(
                "code", "ENGINEERING",
                "name", "Changed by user"
        )).statusCode());
        assertEquals(403, delete(userClient, "/api/projects/" + projectId).statusCode());
    }

    @Test
    void invalidDuplicateAndMissingProjectsReturnSafeErrors() throws Exception {
        HttpClient adminClient = loggedInClient("admin@example.test", "Admin123!");
        HttpResponse<String> invalidResponse = post(adminClient, "/api/projects", Map.of(
                "code", "bad code",
                "name", ""
        ));
        HttpResponse<String> duplicateResponse = post(adminClient, "/api/projects", Map.of(
                "code", "product-operations",
                "name", "Duplicate project"
        ));
        Long existingProjectId = jdbcTemplate.queryForObject(
                "SELECT id FROM projects WHERE code = ?",
                Long.class,
                "ENGINEERING"
        );
        HttpResponse<String> duplicateUpdate = put(adminClient, "/api/projects/" + existingProjectId, Map.of(
                "code", "product-operations",
                "name", "Duplicate project update"
        ));
        HttpResponse<String> missingUpdate = put(adminClient, "/api/projects/9223372036854775807", Map.of(
                "code", "MISSING",
                "name", "Missing project"
        ));
        HttpResponse<String> missingDelete = delete(adminClient, "/api/projects/9223372036854775807");

        assertEquals(400, invalidResponse.statusCode());
        assertEquals("Input tidak valid.", errorMessage(invalidResponse));
        assertEquals(409, duplicateResponse.statusCode());
        assertEquals("Kode project sudah digunakan.", errorMessage(duplicateResponse));
        assertEquals(409, duplicateUpdate.statusCode());
        assertEquals("Kode project sudah digunakan.", errorMessage(duplicateUpdate));
        assertEquals(404, missingUpdate.statusCode());
        assertEquals(404, missingDelete.statusCode());
    }

    private void assertProjectsExcludeInactive(HttpClient client, long inactiveProjectId) throws Exception {
        HttpResponse<String> response = get(client, "/api/projects");
        JsonNode projects = OBJECT_MAPPER.readTree(response.body());

        assertEquals(200, response.statusCode());
        assertTrue(projects.isArray());
        assertTrue(projects.size() > 0);
        for (JsonNode project : projects) {
            assertFalse(project.get("id").asLong() == inactiveProjectId);
        }
    }

    private HttpClient loggedInClient(String email, String password) throws Exception {
        HttpClient client = newClient();
        assertEquals(401, get(client, "/api/me").statusCode());
        HttpRequest request = HttpRequest.newBuilder(uri("/api/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-XSRF-TOKEN", cookieValue(client, "XSRF-TOKEN"))
                .POST(HttpRequest.BodyPublishers.ofString(
                        OBJECT_MAPPER.writeValueAsString(Map.of("email", email, "password", password))
                ))
                .build();
        assertEquals(200, client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(200, get(client, "/api/me").statusCode());
        return client;
    }

    private HttpClient newClient() {
        CookieManager cookieManager = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        return HttpClient.newBuilder().cookieHandler(cookieManager).build();
    }

    private HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(
                HttpRequest.newBuilder(uri(path)).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private HttpResponse<String> post(HttpClient client, String path, Object body) throws Exception {
        return send(client, "POST", path, body);
    }

    private HttpResponse<String> put(HttpClient client, String path, Object body) throws Exception {
        return send(client, "PUT", path, body);
    }

    private HttpResponse<String> delete(HttpClient client, String path) throws Exception {
        return client.send(
                HttpRequest.newBuilder(uri(path))
                        .header("X-XSRF-TOKEN", cookieValue(client, "XSRF-TOKEN"))
                        .DELETE()
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private HttpResponse<String> send(HttpClient client, String method, String path, Object body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .header("X-XSRF-TOKEN", cookieValue(client, "XSRF-TOKEN"))
                .method(method, HttpRequest.BodyPublishers.ofString(OBJECT_MAPPER.writeValueAsString(body)))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private String uniqueCode(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private String cookieValue(HttpClient client, String name) {
        CookieManager cookieManager = (CookieManager) client.cookieHandler().orElseThrow();
        return cookieManager.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals(name))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing cookie: " + name));
    }

    private String errorMessage(HttpResponse<String> response) throws Exception {
        return OBJECT_MAPPER.readTree(response.body()).get("message").asText();
    }
}
