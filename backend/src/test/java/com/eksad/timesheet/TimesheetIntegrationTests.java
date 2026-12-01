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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TimesheetIntegrationTests {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> createdTimesheetIds = new ArrayList<>();

    @AfterEach
    void cleanUpCreatedTimesheets() {
        for (Long id : createdTimesheetIds) {
            jdbcTemplate.update("DELETE FROM timesheets WHERE id = ?", id);
        }
        createdTimesheetIds.clear();
    }

    @Test
    void ownerComesFromSessionAndAdminMayReadButNeverModifyAnotherUsersEntry() throws Exception {
        long user1Id = userId("user1@example.test");
        long user2Id = userId("user2@example.test");
        HttpClient user1Client = loggedInClient("user1@example.test", "User123!");
        HttpResponse<String> createResponse = createTimesheet(user1Client, Map.of(
                "userId", user2Id,
                "projectId", projectId("PRODUCT-OPERATIONS"),
                "workDate", "2026-11-24",
                "activity", "Implement timesheet API",
                "durationMinutes", 45
        ));

        assertEquals(201, createResponse.statusCode());
        JsonNode created = OBJECT_MAPPER.readTree(createResponse.body());
        long timesheetId = created.get("id").asLong();
        createdTimesheetIds.add(timesheetId);
        assertEquals(user1Id, created.get("userId").asLong());

        HttpClient user2Client = loggedInClient("user2@example.test", "User123!");
        assertEquals(403, get(user2Client, "/api/timesheets/" + timesheetId).statusCode());
        JsonNode user2List = OBJECT_MAPPER.readTree(get(user2Client, "/api/timesheets").body());
        assertEquals(0, user2List.get("totalElements").asInt());

        HttpClient adminClient = loggedInClient("admin@example.test", "Admin123!");
        assertEquals(200, get(adminClient, "/api/timesheets/" + timesheetId).statusCode());
        assertEquals(403, put(adminClient, "/api/timesheets/" + timesheetId, validUpdate()).statusCode());
        assertEquals(403, delete(adminClient, "/api/timesheets/" + timesheetId).statusCode());
    }

    @Test
    void ownerCanUpdateAndDeleteOwnTimesheet() throws Exception {
        HttpClient ownerClient = loggedInClient("user1@example.test", "User123!");
        HttpResponse<String> createResponse = createTimesheet(ownerClient, validCreate());
        assertEquals(201, createResponse.statusCode());
        long timesheetId = OBJECT_MAPPER.readTree(createResponse.body()).get("id").asLong();
        createdTimesheetIds.add(timesheetId);

        HttpResponse<String> invalidUpdateResponse = put(
                ownerClient,
                "/api/timesheets/" + timesheetId,
                Map.of(
                        "projectId", projectId("PRODUCT-OPERATIONS"),
                        "workDate", "2026-11-24",
                        "activity", "Invalid update duration",
                        "durationMinutes", 0
                )
        );
        assertEquals(400, invalidUpdateResponse.statusCode());
        assertEquals(400, putTimesheetJson(ownerClient, "/api/timesheets/" + timesheetId, """
                {
                  "projectId": %d,
                  "workDate": "2026-11-24",
                  "activity": "Invalid fractional update",
                  "durationMinutes": 1.5
                }
                """.formatted(projectId("PRODUCT-OPERATIONS"))).statusCode());

        HttpResponse<String> updateResponse = put(
                ownerClient,
                "/api/timesheets/" + timesheetId,
                validUpdate()
        );
        assertEquals(200, updateResponse.statusCode());
        JsonNode updated = OBJECT_MAPPER.readTree(updateResponse.body());
        assertEquals("Updated activity", updated.get("activity").asText());
        assertEquals(60, updated.get("durationMinutes").asInt());
        assertEquals("Data Analytics", updated.get("projectName").asText());

        assertEquals(204, delete(ownerClient, "/api/timesheets/" + timesheetId).statusCode());
        assertEquals(404, get(ownerClient, "/api/timesheets/" + timesheetId).statusCode());
    }

    @Test
    void durationMustBeAPositiveIntegerAndProjectMustBeActive() throws Exception {
        HttpClient ownerClient = loggedInClient("user1@example.test", "User123!");

        assertEquals(400, createTimesheet(ownerClient, createWithDuration(0)).statusCode());
        assertEquals(400, createTimesheet(ownerClient, createWithDuration(-1)).statusCode());
        assertEquals(400, createTimesheetJson(ownerClient, """
                {
                  "projectId": %d,
                  "workDate": "2026-11-24",
                  "activity": "Invalid fractional duration",
                  "durationMinutes": 1.5
                }
                """.formatted(projectId("PRODUCT-OPERATIONS"))).statusCode());
        assertEquals(400, createTimesheetJson(ownerClient, """
                {
                  "projectId": %d,
                  "workDate": "2026-11-24",
                  "activity": "Missing duration"
                }
                """.formatted(projectId("PRODUCT-OPERATIONS"))).statusCode());
        assertEquals(404, createTimesheet(ownerClient, createWithProject(Long.MAX_VALUE)).statusCode());
    }

    @Test
    void listFiltersAreInclusiveAndPaginationHasStableMetadata() throws Exception {
        HttpClient ownerClient = loggedInClient("user1@example.test", "User123!");
        long timesheetProjectId = projectId("PRODUCT-OPERATIONS");
        long operationsProjectId = projectId("DATA-ANALYTICS");
        createAndTrack(ownerClient, createWithDateAndProject("2026-11-23", timesheetProjectId));
        createAndTrack(ownerClient, createWithDateAndProject("2026-11-24", timesheetProjectId));
        createAndTrack(ownerClient, createWithDateAndProject("2026-11-24", operationsProjectId));

        HttpResponse<String> filteredResponse = get(
                ownerClient,
                "/api/timesheets?date_from=2026-11-24&date_to=2026-11-24&project_id=" + timesheetProjectId
        );
        JsonNode filtered = OBJECT_MAPPER.readTree(filteredResponse.body());

        assertEquals(200, filteredResponse.statusCode());
        assertEquals(1, filtered.get("totalElements").asInt());
        assertEquals(1, filtered.get("content").size());
        assertEquals("2026-11-24", filtered.get("content").get(0).get("workDate").asText());

        JsonNode firstPage = OBJECT_MAPPER.readTree(
                get(ownerClient, "/api/timesheets?size=1&page=0").body()
        );
        assertEquals(1, firstPage.get("content").size());
        assertEquals(3, firstPage.get("totalElements").asInt());
        assertEquals(3, firstPage.get("totalPages").asInt());
    }

    @Test
    void invalidDateRangeAndPaginationReturnBadRequest() throws Exception {
        HttpClient ownerClient = loggedInClient("user1@example.test", "User123!");

        HttpResponse<String> invalidRange = get(
                ownerClient,
                "/api/timesheets?date_from=2026-11-25&date_to=2026-11-24"
        );
        HttpResponse<String> invalidDate = get(
                ownerClient,
                "/api/timesheets?date_from=not-a-date"
        );
        HttpResponse<String> invalidPage = get(ownerClient, "/api/timesheets?page=-1");
        HttpResponse<String> invalidSize = get(ownerClient, "/api/timesheets?size=101");

        assertEquals(400, invalidRange.statusCode());
        assertEquals(400, invalidDate.statusCode());
        assertEquals(400, invalidPage.statusCode());
        assertEquals(400, invalidSize.statusCode());
    }

    private Map<String, Object> validCreate() {
        return createWithDateAndProject("2026-11-24", projectId("PRODUCT-OPERATIONS"));
    }

    private Map<String, Object> validUpdate() {
        return Map.of(
                "projectId", projectId("DATA-ANALYTICS"),
                "workDate", "2026-11-25",
                "activity", "Updated activity",
                "durationMinutes", 60,
                "notes", "Updated notes"
        );
    }

    private Map<String, Object> createWithDuration(Object duration) {
        return Map.of(
                "projectId", projectId("PRODUCT-OPERATIONS"),
                "workDate", "2026-11-24",
                "activity", "Duration validation",
                "durationMinutes", duration
        );
    }

    private Map<String, Object> createWithProject(long projectId) {
        return Map.of(
                "projectId", projectId,
                "workDate", "2026-11-24",
                "activity", "Unknown project",
                "durationMinutes", 15
        );
    }

    private Map<String, Object> createWithDateAndProject(String date, long projectId) {
        return Map.of(
                "projectId", projectId,
                "workDate", date,
                "activity", "Filter test activity",
                "durationMinutes", 30
        );
    }

    private long createAndTrack(HttpClient client, Map<String, Object> body) throws Exception {
        HttpResponse<String> response = createTimesheet(client, body);
        assertEquals(201, response.statusCode());
        long id = OBJECT_MAPPER.readTree(response.body()).get("id").asLong();
        createdTimesheetIds.add(id);
        return id;
    }

    private long userId(String email) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email));
    }

    private long projectId(String code) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject("SELECT id FROM projects WHERE code = ?", Long.class, code));
    }

    private HttpClient loggedInClient(String email, String password) throws Exception {
        HttpClient client = newClient();
        assertEquals(401, get(client, "/api/me").statusCode());
        String csrfToken = cookieValue(client, "XSRF-TOKEN");
        HttpResponse<String> loginResponse = sendJson(
                client,
                "POST",
                "/api/auth/login",
                csrfToken,
                Map.of("email", email, "password", password)
        );
        assertEquals(200, loginResponse.statusCode());
        assertEquals(200, get(client, "/api/me").statusCode());
        return client;
    }

    private HttpClient newClient() {
        CookieManager cookieManager = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        return HttpClient.newBuilder().cookieHandler(cookieManager).build();
    }

    private HttpResponse<String> get(HttpClient client, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path)).GET().build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> createTimesheet(HttpClient client, Object body) throws Exception {
        return sendJson(client, "POST", "/api/timesheets", cookieValue(client, "XSRF-TOKEN"), body);
    }

    private HttpResponse<String> createTimesheetJson(HttpClient client, String json) throws Exception {
        return sendRawJson(client, "POST", "/api/timesheets", cookieValue(client, "XSRF-TOKEN"), json);
    }

    private HttpResponse<String> put(HttpClient client, String path, Object body) throws Exception {
        return sendJson(client, "PUT", path, cookieValue(client, "XSRF-TOKEN"), body);
    }

    private HttpResponse<String> putTimesheetJson(HttpClient client, String path, String json) throws Exception {
        return sendRawJson(client, "PUT", path, cookieValue(client, "XSRF-TOKEN"), json);
    }

    private HttpResponse<String> delete(HttpClient client, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("X-XSRF-TOKEN", cookieValue(client, "XSRF-TOKEN"))
                .DELETE()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> sendJson(
            HttpClient client,
            String method,
            String path,
            String csrfToken,
            Object body
    ) throws Exception {
        return sendRawJson(
                client,
                method,
                path,
                csrfToken,
                OBJECT_MAPPER.writeValueAsString(body)
        );
    }

    private HttpResponse<String> sendRawJson(
            HttpClient client,
            String method,
            String path,
            String csrfToken,
            String json
    ) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .header("X-XSRF-TOKEN", csrfToken)
                .method(method, HttpRequest.BodyPublishers.ofString(json))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private String cookieValue(HttpClient client, String name) {
        CookieManager cookieManager = (CookieManager) client.cookieHandler().orElseThrow();
        return cookieManager.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals(name))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing cookie: " + name));
    }
}
