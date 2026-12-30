package io.github.v4runsharma;

import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.json.JSONObject;

/** Keeps cookies and echoes the CSRF token, as the dashboard does. */
class TestBrowser {

  record Reply(int status, JSONObject body, String raw, HttpHeaders headers) {
    String code() {
      return body.optString("code");
    }
  }

  private final int port;

  TestBrowser(int port) {
    this.port = port;
  }

  final Map<String, String> cookies = new ConcurrentHashMap<>();
  private final HttpClient client = HttpClient.newHttpClient();

  /** Fetches a CSRF token, which login and logout throw away. */
  TestBrowser ready() throws Exception {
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

  /** {@code headers} are extra ones: name, value, name, value. */
  Reply json(String method, String path, String body, String... headers) throws Exception {
    HttpRequest.Builder request = request(path)
        .header("Content-Type", "application/json")
        .method(method, BodyPublishers.ofString(body));
    if (headers.length > 0) {
      request.headers(headers);
    }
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
    return new Reply(response.statusCode(), new JSONObject(body.startsWith("{") ? body : "{}"),
        body, response.headers());
  }

}
