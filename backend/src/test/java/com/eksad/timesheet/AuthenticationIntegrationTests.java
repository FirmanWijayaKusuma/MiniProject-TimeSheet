package com.eksad.timesheet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthenticationIntegrationTests {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void unknownEmailAndWrongPasswordReturnTheSameError() throws Exception {
        HttpClient unknownEmailClient = newClient();
        HttpResponse<String> unknownEmailResponse = login(
                unknownEmailClient,
                "missing@example.test",
                "Wrong123!"
        );

        HttpClient wrongPasswordClient = newClient();
        HttpResponse<String> wrongPasswordResponse = login(
                wrongPasswordClient,
                "user1@example.test",
                "Wrong123!"
        );

        assertEquals(401, unknownEmailResponse.statusCode());
        assertEquals(unknownEmailResponse.body(), wrongPasswordResponse.body());
        assertEquals("Email atau password tidak valid.", errorMessage(unknownEmailResponse));
    }

    @Test
    void inactiveAccountCannotLoginAndUsesTheGenericError() throws Exception {
        jdbcTemplate.update("UPDATE users SET active = FALSE WHERE email = ?", "user1@example.test");
        try {
            HttpResponse<String> response = login(newClient(), "user1@example.test", "User123!");

            assertEquals(401, response.statusCode());
            assertEquals("Email atau password tidak valid.", errorMessage(response));
        } finally {
            jdbcTemplate.update("UPDATE users SET active = TRUE WHERE email = ?", "user1@example.test");
        }
    }

    @Test
    void loginRequiresCsrfToken() throws Exception {
        HttpClient client = newClient();
        String requestBody = OBJECT_MAPPER.writeValueAsString(Map.of(
                "email", "user1@example.test",
                "password", "User123!"
        ));
        HttpRequest request = HttpRequest.newBuilder(uri("/api/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        assertEquals(403, client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test
    void localViteLoopbackAliasIsAllowedByCors() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/api/auth/login"))
                .header("Origin", "http://127.0.0.1:5173")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type,x-xsrf-token")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .build();

        HttpResponse<String> response = newClient().send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );

        assertEquals(200, response.statusCode());
        assertEquals(
                "http://127.0.0.1:5173",
                response.headers().firstValue("Access-Control-Allow-Origin").orElse(null)
        );
    }

    @Test
    void activeUserCanLoginAndReadCurrentUser() throws Exception {
        HttpClient client = newClient();
        HttpResponse<String> loginResponse = login(client, "user1@example.test", "User123!");

        assertEquals(200, loginResponse.statusCode());
        assertNotNull(cookieValue(client, "JSESSIONID"));

        HttpResponse<String> currentUserResponse = getCurrentUser(client);

        assertEquals(200, currentUserResponse.statusCode());
        JsonNode currentUser = OBJECT_MAPPER.readTree(currentUserResponse.body());
        assertEquals("user1@example.test", currentUser.get("email").asText());
        assertEquals("USER", currentUser.get("role").asText());
    }

    @Test
    void loginEmailIsCaseInsensitive() throws Exception {
        HttpClient client = newClient();
        HttpResponse<String> loginResponse = login(client, "User1@Example.TEST", "User123!");

        assertEquals(200, loginResponse.statusCode());
        JsonNode currentUser = OBJECT_MAPPER.readTree(getCurrentUser(client).body());
        assertEquals("user1@example.test", currentUser.get("email").asText());
    }

    @Test
    void logoutInvalidatesTheSession() throws Exception {
        HttpClient client = newClient();
        assertEquals(200, login(client, "user1@example.test", "User123!").statusCode());
        assertEquals(200, getCurrentUser(client).statusCode());

        HttpResponse<String> logoutResponse = send(
                client,
                "POST",
                "/api/auth/logout",
                cookieValue(client, "XSRF-TOKEN"),
                ""
        );

        assertEquals(204, logoutResponse.statusCode());
        assertEquals(401, getCurrentUser(client).statusCode());
    }

    @Test
    void inactiveAccountCannotUseAnExistingSession() throws Exception {
        HttpClient client = newClient();
        assertEquals(200, login(client, "user1@example.test", "User123!").statusCode());

        jdbcTemplate.update("UPDATE users SET active = FALSE WHERE email = ?", "user1@example.test");
        try {
            HttpResponse<String> response = getCurrentUser(client);
            assertEquals(401, response.statusCode());
            assertEquals("Autentikasi diperlukan.", errorMessage(response));
        } finally {
            jdbcTemplate.update("UPDATE users SET active = TRUE WHERE email = ?", "user1@example.test");
        }
    }

    private HttpClient newClient() {
        CookieManager cookieManager = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        return HttpClient.newBuilder()
                .cookieHandler(cookieManager)
                .build();
    }

    private HttpResponse<String> login(HttpClient client, String email, String password) throws Exception {
        HttpResponse<String> initialResponse = getCurrentUser(client);
        assertEquals(401, initialResponse.statusCode());
        String csrfToken = cookieValue(client, "XSRF-TOKEN");
        String requestBody = OBJECT_MAPPER.writeValueAsString(Map.of(
                "email", email,
                "password", password
        ));

        return send(client, "POST", "/api/auth/login", csrfToken, requestBody);
    }

    private HttpResponse<String> getCurrentUser(HttpClient client) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/api/me"))
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> send(
            HttpClient client,
            String method,
            String path,
            String csrfToken,
            String body
    ) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .header("X-XSRF-TOKEN", csrfToken)
                .method(method, body.isEmpty()
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body))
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
