package io.github.v4runsharma;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "moneyfollows.admin.email=Admin@Example.test",
    "moneyfollows.admin.password=test-admin-password"})
@Import(TestcontainersConfiguration.class)
class SecurityIT {

  private static final String PASSWORD = "test-customer-password";

  @LocalServerPort
  int port;

  @Autowired
  JdbcTemplate jdbc;

  @Test
  void anonymousRequestsGetA401AndACsrfCookie() throws Exception {
    Browser browser = new Browser();
    Reply me = browser.get("/api/v1/auth/me");
    assertThat(me.status()).isEqualTo(401);
    assertThat(me.code()).isEqualTo("UNAUTHENTICATED");
    assertThat(browser.cookies).containsKey("XSRF-TOKEN");
  }

  @Test
  void healthNeedsNoLogin() throws Exception {
    assertThat(new Browser().get("/actuator/health").status()).isEqualTo(200);
  }

  @Test
  void postsWithoutACsrfTokenAreRejected() throws Exception {
    for (String path : new String[] {"/api/v1/auth/register", "/api/v1/auth/login"}) {
      Reply reply = new Browser().post(path, "application/json", "{}");
      assertThat(reply.status()).isEqualTo(403);
      assertThat(reply.code()).isEqualTo("FORBIDDEN");
    }
  }

  @Test
  void registerLoginAndLogout() throws Exception {
    String email = newEmail();
    Browser browser = new Browser().ready();
    assertThat(browser.register("Asha Rao", "  " + email.toUpperCase() + " ", PASSWORD).status())
        .isEqualTo(201);

    assertThat(browser.login(email.toUpperCase(), PASSWORD).status()).isEqualTo(204);
    String firstSession = browser.cookies.get("JSESSIONID");

    // Logging in again must issue a new session id, so a planted one is useless
    browser.ready();
    assertThat(browser.login(email, PASSWORD).status()).isEqualTo(204);
    assertThat(browser.cookies.get("JSESSIONID")).isNotNull().isNotEqualTo(firstSession);

    Reply me = browser.get("/api/v1/auth/me");
    assertThat(me.status()).isEqualTo(200);
    assertThat(me.body().getString("email")).isEqualTo(email);
    assertThat(me.body().getString("role")).isEqualTo("CUSTOMER");
    assertThat(me.body().getString("fullName")).isEqualTo("Asha Rao");

    String oldSession = browser.cookies.get("JSESSIONID");
    assertThat(browser.post("/api/v1/auth/logout", "application/json", "").status())
        .isEqualTo(204);
    browser.cookies.put("JSESSIONID", oldSession);
    assertThat(browser.get("/api/v1/auth/me").status()).isEqualTo(401);
  }

  @Test
  void anEmailCanBeRegisteredOnlyOnce() throws Exception {
    String email = newEmail();
    Browser browser = new Browser().ready();
    assertThat(browser.register("First", email, PASSWORD).status()).isEqualTo(201);
    Reply second = browser.register("Second", email.toUpperCase(), PASSWORD);
    assertThat(second.status()).isEqualTo(409);
    assertThat(second.code()).isEqualTo("EMAIL_TAKEN");
    assertThat(jdbc.queryForObject(
        "SELECT count(*) FROM customers WHERE email = ?", Integer.class, email)).isOne();
  }

  @Test
  void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
    String email = newEmail();
    Browser browser = new Browser().ready();
    assertThat(browser.register("Asha", email, PASSWORD).status()).isEqualTo(201);
    for (var attempt : new String[][] {
        {email, "wrong-password-123"}, {newEmail(), PASSWORD}, {email, "x".repeat(100)}}) {
      Reply reply = browser.ready().login(attempt[0], attempt[1]);
      assertThat(reply.status()).isEqualTo(401);
      assertThat(reply.code()).isEqualTo("BAD_CREDENTIALS");
    }
  }

  @Test
  void rejectsInvalidRegistrations() throws Exception {
    Browser browser = new Browser().ready();
    for (var body : new String[][] {
        {" ", newEmail(), PASSWORD},
        {"Asha", "not-an-email", PASSWORD},
        {"Asha", newEmail(), "short"},
        // 25 characters, but 75 bytes
        {"Asha", newEmail(), "\u20ac".repeat(25)}}) {
      Reply reply = browser.register(body[0], body[1], body[2]);
      assertThat(reply.status()).isEqualTo(400);
      assertThat(reply.code()).isEqualTo("VALIDATION_FAILED");
    }
  }

  @Test
  void theConfiguredAdminCanLogIn() throws Exception {
    Browser browser = new Browser().ready();
    assertThat(browser.login("admin@example.test", "test-admin-password").status())
        .isEqualTo(204);
    Reply me = browser.get("/api/v1/auth/me");
    assertThat(me.body().getString("role")).isEqualTo("ADMIN");
    assertThat(me.body().isNull("fullName") || !me.body().has("fullName")).isTrue();
  }

  private static String newEmail() {
    return UUID.randomUUID() + "@example.test";
  }

  private record Reply(int status, JSONObject body) {
    String code() {
      return body.optString("code");
    }
  }

  /** Keeps cookies and echoes the CSRF token, as the dashboard does. */
  private class Browser {

    final Map<String, String> cookies = new HashMap<>();
    private final HttpClient client = HttpClient.newHttpClient();

    /** Fetches a CSRF token, which login and logout throw away. */
    Browser ready() throws Exception {
      get("/api/v1/auth/me");
      return this;
    }

    Reply get(String path) throws Exception {
      return send(request(path).GET());
    }

    Reply post(String path, String contentType, String body) throws Exception {
      HttpRequest.Builder request = request(path)
          .header("Content-Type", contentType)
          .POST(BodyPublishers.ofString(body));
      String token = cookies.get("XSRF-TOKEN");
      if (token != null) {
        request.header("X-XSRF-TOKEN", token);
      }
      return send(request);
    }

    Reply register(String fullName, String email, String password) throws Exception {
      return post("/api/v1/auth/register", "application/json", new JSONObject()
          .put("fullName", fullName).put("email", email).put("password", password).toString());
    }

    Reply login(String email, String password) throws Exception {
      return post("/api/v1/auth/login", "application/x-www-form-urlencoded",
          "email=" + URLEncoder.encode(email, StandardCharsets.UTF_8)
              + "&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8));
    }

    private HttpRequest.Builder request(String path) {
      HttpRequest.Builder request =
          HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
      if (!cookies.isEmpty()) {
        request.header("Cookie", cookies.entrySet().stream()
            .map(e -> e.getKey() + "=" + e.getValue())
            .collect(Collectors.joining("; ")));
      }
      return request;
    }

    private Reply send(HttpRequest.Builder request) throws Exception {
      HttpResponse<String> response = client.send(request.build(), BodyHandlers.ofString());
      for (String header : response.headers().allValues("Set-Cookie")) {
        for (HttpCookie cookie : HttpCookie.parse(header)) {
          if (cookie.getValue().isEmpty() || cookie.getMaxAge() == 0) {
            cookies.remove(cookie.getName());
          } else {
            cookies.put(cookie.getName(), cookie.getValue());
          }
        }
      }
      String body = response.body();
      return new Reply(response.statusCode(), new JSONObject(body.isEmpty() ? "{}" : body));
    }

  }

}
