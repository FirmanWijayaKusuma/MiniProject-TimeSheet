package com.eksad.timesheet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UserManagementIntegrationTests {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String createdEmail;

    @AfterEach
    void cleanUpCreatedUser() {
        if (createdEmail != null) {
            jdbcTemplate.update("DELETE FROM users WHERE email = ?", createdEmail);
            createdEmail = null;
        }
    }

    @Test
    void onlyAdminCanReadUserListAndResponsesDoNotExposePasswordHashes() throws Exception {
        HttpClient adminClient = loggedInClient("admin@example.test", "Admin123!");
        HttpResponse<String> adminResponse = get(adminClient, "/api/users");

        assertEquals(200, adminResponse.statusCode());
        JsonNode users = OBJECT_MAPPER.readTree(adminResponse.body());
        assertTrue(users.size() >= 3);
        assertFalse(adminResponse.body().contains("passwordHash"));
        assertFalse(adminResponse.body().contains("password_hash"));

        HttpClient userClient = loggedInClient("user1@example.test", "User123!");
        assertEquals(403, get(userClient, "/api/users").statusCode());
    }

    @Test
    void adminCanCreateUserAndPasswordIsStoredAsBcryptHash() throws Exception {
        String email = uniqueEmail();
        createdEmail = email;
        HttpClient adminClient = loggedInClient("admin@example.test", "Admin123!");
        HttpResponse<String> response = post(adminClient, "/api/users", Map.of(
                "name", "New Demo User",
                "email", email.toUpperCase(),
                "password", "Secure123!",
                "role", "USER"
        ));

        assertEquals(201, response.statusCode());
        JsonNode user = OBJECT_MAPPER.readTree(response.body());
        assertEquals(email, user.get("email").asText());
        assertEquals("USER", user.get("role").asText());
        assertTrue(user.get("active").asBoolean());
        assertFalse(response.body().contains("Secure123!"));

        String passwordHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM users WHERE email = ?",
                String.class,
                email
        );
        assertTrue(passwordEncoder.matches("Secure123!", passwordHash));
    }

    @Test
    void duplicateEmailReturnsConflict() throws Exception {
        HttpClient adminClient = loggedInClient("admin@example.test", "Admin123!");
        HttpResponse<String> response = post(adminClient, "/api/users", Map.of(
                "name", "Duplicate Demo User",
                "email", "USER1@example.test",
                "password", "Secure123!",
                "role", "USER"
        ));

        assertEquals(409, response.statusCode());
        assertEquals("Email sudah digunakan.", errorMessage(response));
    }

    @Test
    void adminCanUpdateAndDeactivateAnAccount() throws Exception {
        String email = uniqueEmail();
        createdEmail = email;
        HttpClient adminClient = loggedInClient("admin@example.test", "Admin123!");
        HttpResponse<String> createResponse = post(adminClient, "/api/users", Map.of(
                "name", "Account To Disable",
                "email", email,
                "password", "Secure123!",
                "role", "USER"
        ));
        assertEquals(201, createResponse.statusCode());
        long userId = OBJECT_MAPPER.readTree(createResponse.body()).get("id").asLong();

        HttpClient userClient = loggedInClient(email, "Secure123!");
        assertEquals(200, get(userClient, "/api/me").statusCode());

        HttpResponse<String> updateResponse = patch(adminClient, "/api/users/" + userId, Map.of(
                "name", "Updated Demo User",
                "role", "ADMIN",
                "active", false
        ));

        assertEquals(200, updateResponse.statusCode());
        JsonNode updatedUser = OBJECT_MAPPER.readTree(updateResponse.body());
        assertEquals("Updated Demo User", updatedUser.get("name").asText());
        assertEquals("ADMIN", updatedUser.get("role").asText());
        assertFalse(updatedUser.get("active").asBoolean());
        assertEquals(401, get(userClient, "/api/me").statusCode());
    }

    @Test
    void roleChangesTakeEffectForAnExistingSession() throws Exception {
        HttpClient adminClient = loggedInClient("admin@example.test", "Admin123!");
        HttpClient userClient = loggedInClient("user1@example.test", "User123!");
        long userId = Objects.requireNonNull(jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE email = ?",
                Long.class,
                "user1@example.test"
        ));

        try {
            HttpResponse<String> updateResponse = patch(adminClient, "/api/users/" + userId, Map.of(
                    "role", "ADMIN"
            ));

            assertEquals(200, updateResponse.statusCode());
            assertEquals(200, get(userClient, "/api/users").statusCode());
        } finally {
            jdbcTemplate.update("UPDATE users SET role = 'USER' WHERE id = ?", userId);
        }
    }

    @Test
    void invalidCreateRequestAndUnknownUserReturnSafeErrors() throws Exception {
        HttpClient adminClient = loggedInClient("admin@example.test", "Admin123!");
        HttpResponse<String> invalidResponse = post(adminClient, "/api/users", Map.of(
                "name", "",
                "email", "not-an-email",
                "password", "short",
                "role", "USER"
        ));
        HttpResponse<String> missingUserResponse = patch(
                adminClient,
                "/api/users/9223372036854775807",
                Map.of("name", "Missing User")
        );

        assertEquals(400, invalidResponse.statusCode());
        assertEquals("Input tidak valid.", errorMessage(invalidResponse));
        assertEquals(404, missingUserResponse.statusCode());
        assertEquals("Pengguna tidak ditemukan.", errorMessage(missingUserResponse));
    }

    private String uniqueEmail() {
        return "test-" + UUID.randomUUID() + "@example.test";
    }

    private HttpClient loggedInClient(String email, String password) throws Exception {
        HttpClient client = newClient();
        assertEquals(401, get(client, "/api/me").statusCode());
        String csrfToken = cookieValue(client, "XSRF-TOKEN");
        HttpResponse<String> response = send(client, "POST", "/api/auth/login", csrfToken, Map.of(
                "email", email,
                "password", password
        ));
        assertEquals(200, response.statusCode());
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

    private HttpResponse<String> post(HttpClient client, String path, Object body) throws Exception {
        return send(client, "POST", path, cookieValue(client, "XSRF-TOKEN"), body);
    }

    private HttpResponse<String> patch(HttpClient client, String path, Object body) throws Exception {
        return send(client, "PATCH", path, cookieValue(client, "XSRF-TOKEN"), body);
    }

    private HttpResponse<String> send(
            HttpClient client,
            String method,
            String path,
            String csrfToken,
            Object body
    ) throws Exception {
        String json = OBJECT_MAPPER.writeValueAsString(body);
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

    private String errorMessage(HttpResponse<String> response) throws Exception {
        return OBJECT_MAPPER.readTree(response.body()).get("message").asText();
    }
}
