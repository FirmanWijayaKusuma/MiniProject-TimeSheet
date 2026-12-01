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
class TimesheetReportIntegrationTests {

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
    void userSeesOnlyOwnTotalsAndAdminCanFilterByUser() throws Exception {
        long projectA = projectId("PRODUCT-OPERATIONS");
        long projectB = projectId("DATA-ANALYTICS");
        createTimesheet("user1@example.test", "User123!", projectA, "2026-11-24", 60);
        createTimesheet("user1@example.test", "User123!", projectA, "2026-11-24", 15);
        createTimesheet("user1@example.test", "User123!", projectB, "2026-11-25", 30);
        createTimesheet("user2@example.test", "User123!", projectA, "2026-11-24", 120);

        HttpClient userClient = loggedInClient("user1@example.test", "User123!");
        HttpResponse<String> userResponse = get(
                userClient,
                "/api/reports/timesheets?user_id=" + userId("user2@example.test")
        );
        JsonNode userReport = OBJECT_MAPPER.readTree(userResponse.body());

        assertEquals(200, userResponse.statusCode());
        assertEquals(3, userReport.get("totalEntries").asInt());
        assertEquals(105, userReport.get("totalDurationMinutes").asInt());
        assertEquals("1 jam 45 menit", userReport.get("totalDurationFormatted").asText());
        assertEquals(2, userReport.get("items").size());
        assertEquals(
                userId("user1@example.test"),
                userReport.get("items").get(0).get("userId").asLong()
        );

        HttpClient adminClient = loggedInClient("admin@example.test", "Admin123!");
        JsonNode allReport = OBJECT_MAPPER.readTree(get(adminClient, "/api/reports/timesheets").body());
        assertEquals(4, allReport.get("totalEntries").asInt());
        assertEquals(225, allReport.get("totalDurationMinutes").asInt());
        assertEquals(3, allReport.get("items").size());

        JsonNode filteredAdminReport = OBJECT_MAPPER.readTree(get(
                adminClient,
                "/api/reports/timesheets?user_id=" + userId("user2@example.test")
        ).body());
        assertEquals(1, filteredAdminReport.get("totalEntries").asInt());
        assertEquals(120, filteredAdminReport.get("totalDurationMinutes").asInt());
        assertEquals(
                userId("user2@example.test"),
                filteredAdminReport.get("items").get(0).get("userId").asLong()
        );
    }

    @Test
    void dateAndProjectFiltersAreInclusiveAndEmptyReportHasZeroTotals() throws Exception {
        long projectA = projectId("PRODUCT-OPERATIONS");
        long projectB = projectId("DATA-ANALYTICS");
        createTimesheet("user1@example.test", "User123!", projectA, "2026-11-23", 30);
        createTimesheet("user1@example.test", "User123!", projectA, "2026-11-24", 60);
        createTimesheet("user1@example.test", "User123!", projectB, "2026-11-24", 15);

        HttpClient adminClient = loggedInClient("admin@example.test", "Admin123!");
        String filter = "?date_from=2026-11-24&date_to=2026-11-24&project_id=" + projectA
                + "&user_id=" + userId("user1@example.test");
        HttpResponse<String> filteredResponse = get(adminClient, "/api/reports/timesheets" + filter);
        JsonNode filteredReport = OBJECT_MAPPER.readTree(filteredResponse.body());

        assertEquals(200, filteredResponse.statusCode());
        assertEquals(1, filteredReport.get("totalEntries").asInt());
        assertEquals(60, filteredReport.get("totalDurationMinutes").asInt());
        assertEquals(1, filteredReport.get("items").size());
        assertEquals(projectA, filteredReport.get("items").get(0).get("projectId").asLong());

        JsonNode emptyReport = OBJECT_MAPPER.readTree(get(
                adminClient,
                "/api/reports/timesheets?date_from=2020-01-01&date_to=2020-01-02"
        ).body());
        assertEquals(0, emptyReport.get("totalEntries").asInt());
        assertEquals(0, emptyReport.get("totalDurationMinutes").asInt());
        assertEquals("0 jam 0 menit", emptyReport.get("totalDurationFormatted").asText());
        assertEquals(0, emptyReport.get("items").size());
    }

    @Test
    void reportTotalsFollowTheCreateUpdateDeleteExample() throws Exception {
        HttpClient userClient = loggedInClient("user1@example.test", "User123!");
        long projectId = projectId("PRODUCT-OPERATIONS");
        long firstTimesheetId = createTimesheet(
                userClient,
                projectId,
                "2026-11-24",
                90
        );
        long secondTimesheetId = createTimesheet(
                userClient,
                projectId,
                "2026-11-24",
                30
        );

        assertReportTotals(userClient, 2, 120);

        HttpResponse<String> updateResponse = sendJson(
                userClient,
                "PUT",
                "/api/timesheets/" + firstTimesheetId,
                cookieValue(userClient, "XSRF-TOKEN"),
                Map.of(
                        "projectId", projectId,
                        "workDate", "2026-11-24",
                        "activity", "Updated report example",
                        "durationMinutes", 60
                )
        );
        assertEquals(200, updateResponse.statusCode());
        assertReportTotals(userClient, 2, 90);

        HttpRequest deleteRequest = HttpRequest.newBuilder(uri("/api/timesheets/" + secondTimesheetId))
                .header("X-XSRF-TOKEN", cookieValue(userClient, "XSRF-TOKEN"))
                .DELETE()
                .build();
        assertEquals(204, userClient.send(
                deleteRequest,
                HttpResponse.BodyHandlers.ofString()
        ).statusCode());
        assertReportTotals(userClient, 1, 60);
    }

    @Test
    void invalidDateRangeAndDateFormatReturnBadRequest() throws Exception {
        HttpClient userClient = loggedInClient("user1@example.test", "User123!");

        assertEquals(400, get(
                userClient,
                "/api/reports/timesheets?date_from=2026-11-25&date_to=2026-11-24"
        ).statusCode());
        assertEquals(400, get(
                userClient,
                "/api/reports/timesheets?date_from=not-a-date"
        ).statusCode());
    }

    private long createTimesheet(
            String email,
            String password,
            long projectId,
            String workDate,
            int durationMinutes
    ) throws Exception {
        HttpClient client = loggedInClient(email, password);
        return createTimesheet(client, projectId, workDate, durationMinutes);
    }

    private long createTimesheet(
            HttpClient client,
            long projectId,
            String workDate,
            int durationMinutes
    ) throws Exception {
        HttpResponse<String> response = sendJson(
                client,
                "POST",
                "/api/timesheets",
                cookieValue(client, "XSRF-TOKEN"),
                Map.of(
                        "projectId", projectId,
                        "workDate", workDate,
                        "activity", "Report integration test",
                        "durationMinutes", durationMinutes
                )
        );
        assertEquals(201, response.statusCode());
        long timesheetId = OBJECT_MAPPER.readTree(response.body()).get("id").asLong();
        createdTimesheetIds.add(timesheetId);
        return timesheetId;
    }

    private void assertReportTotals(HttpClient client, int expectedEntries, long expectedMinutes)
            throws Exception {
        HttpResponse<String> response = get(client, "/api/reports/timesheets");
        assertEquals(200, response.statusCode());
        JsonNode report = OBJECT_MAPPER.readTree(response.body());
        assertEquals(expectedEntries, report.get("totalEntries").asInt());
        assertEquals(expectedMinutes, report.get("totalDurationMinutes").asLong());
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
        HttpResponse<String> loginResponse = sendJson(
                client,
                "POST",
                "/api/auth/login",
                cookieValue(client, "XSRF-TOKEN"),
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

    private HttpResponse<String> sendJson(
            HttpClient client,
            String method,
            String path,
            String csrfToken,
            Object body
    ) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .header("X-XSRF-TOKEN", csrfToken)
                .method(method, HttpRequest.BodyPublishers.ofString(OBJECT_MAPPER.writeValueAsString(body)))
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
