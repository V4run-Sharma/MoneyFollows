package io.github.v4runsharma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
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
    TestBrowser browser = browser();
    TestBrowser.Reply me = browser.get("/api/v1/auth/me");
    assertThat(me.status()).isEqualTo(401);
    assertThat(me.code()).isEqualTo("UNAUTHENTICATED");
    assertThat(browser.cookies).containsKey("XSRF-TOKEN");
  }

  @Test
  void healthNeedsNoLogin() throws Exception {
    assertThat(browser().get("/actuator/health").status()).isEqualTo(200);
  }

  @Test
  void postsWithoutACsrfTokenAreRejected() throws Exception {
    for (String path : new String[] {"/api/v1/auth/register", "/api/v1/auth/login"}) {
      TestBrowser.Reply reply = browser().post(path, "application/json", "{}");
      assertThat(reply.status()).isEqualTo(403);
      assertThat(reply.code()).isEqualTo("FORBIDDEN");
    }
  }

  @Test
  void registerLoginAndLogout() throws Exception {
    String email = newEmail();
    TestBrowser browser = browser().ready();
    assertThat(browser.register("Asha Rao", "  " + email.toUpperCase() + " ", PASSWORD).status())
        .isEqualTo(201);

    assertThat(browser.login(email.toUpperCase(), PASSWORD).status()).isEqualTo(204);
    String firstSession = browser.cookies.get("JSESSIONID");

    // Logging in again must issue a new session id, so a planted one is useless
    browser.ready();
    assertThat(browser.login(email, PASSWORD).status()).isEqualTo(204);
    assertThat(browser.cookies.get("JSESSIONID")).isNotNull().isNotEqualTo(firstSession);

    TestBrowser.Reply me = browser.get("/api/v1/auth/me");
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
    TestBrowser browser = browser().ready();
    assertThat(browser.register("First", email, PASSWORD).status()).isEqualTo(201);
    TestBrowser.Reply second = browser.register("Second", email.toUpperCase(), PASSWORD);
    assertThat(second.status()).isEqualTo(409);
    assertThat(second.code()).isEqualTo("EMAIL_TAKEN");
    assertThat(jdbc.queryForObject(
        "SELECT count(*) FROM customers WHERE email = ?", Integer.class, email)).isOne();
  }

  @Test
  void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
    String email = newEmail();
    TestBrowser browser = browser().ready();
    assertThat(browser.register("Asha", email, PASSWORD).status()).isEqualTo(201);
    for (var attempt : new String[][] {
        {email, "wrong-password-123"}, {newEmail(), PASSWORD}, {email, "x".repeat(100)}}) {
      TestBrowser.Reply reply = browser.ready().login(attempt[0], attempt[1]);
      assertThat(reply.status()).isEqualTo(401);
      assertThat(reply.code()).isEqualTo("BAD_CREDENTIALS");
    }
  }

  @Test
  void rejectsInvalidRegistrations() throws Exception {
    TestBrowser browser = browser().ready();
    for (var body : new String[][] {
        {" ", newEmail(), PASSWORD},
        {"Asha", "not-an-email", PASSWORD},
        {"Asha", newEmail(), "short"},
        // 25 characters, but 75 bytes
        {"Asha", newEmail(), "\u20ac".repeat(25)}}) {
      TestBrowser.Reply reply = browser.register(body[0], body[1], body[2]);
      assertThat(reply.status()).isEqualTo(400);
      assertThat(reply.code()).isEqualTo("VALIDATION_FAILED");
    }
  }

  @Test
  void theConfiguredAdminCanLogIn() throws Exception {
    TestBrowser browser = browser().ready();
    assertThat(browser.login("admin@example.test", "test-admin-password").status())
        .isEqualTo(204);
    TestBrowser.Reply me = browser.get("/api/v1/auth/me");
    assertThat(me.body().getString("role")).isEqualTo("ADMIN");
    assertThat(me.body().isNull("fullName") || !me.body().has("fullName")).isTrue();
  }

  private static String newEmail() {
    return UUID.randomUUID() + "@example.test";
  }

  private TestBrowser browser() {
    return new TestBrowser(port);
  }

}
