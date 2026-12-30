package io.github.v4runsharma;

import static org.assertj.core.api.Assertions.assertThat;

import com.webauthn4j.data.AuthenticatorSelectionCriteria;
import com.webauthn4j.data.PublicKeyCredentialCreationOptions;
import com.webauthn4j.data.PublicKeyCredentialParameters;
import com.webauthn4j.data.PublicKeyCredentialRequestOptions;
import com.webauthn4j.data.PublicKeyCredentialRpEntity;
import com.webauthn4j.data.PublicKeyCredentialType;
import com.webauthn4j.data.PublicKeyCredentialUserEntity;
import com.webauthn4j.data.ResidentKeyRequirement;
import com.webauthn4j.data.UserVerificationRequirement;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;
import com.webauthn4j.data.client.Origin;
import com.webauthn4j.data.client.challenge.DefaultChallenge;
import com.webauthn4j.test.EmulatorUtil;
import com.webauthn4j.test.client.ClientPlatform;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

/** A software authenticator takes the place of Touch ID and the like. */
class PasskeyIT extends ApiTest {

  private static final String PASSKEYS = "/api/v1/auth/passkeys";

  @Test
  void switchesUsersInANewSession() throws Exception {
    String raviEmail = UUID.randomUUID() + "@example.test";
    TestBrowser ravi = customer("Ravi", raviEmail);
    ClientPlatform ravisPasskey = device();
    assertThat(enrol(ravi, ravisPasskey).status()).isEqualTo(201);

    TestBrowser shared = customer();
    Account ashas = account(shared, "100");
    String ashasSession = shared.cookies.get("JSESSIONID");
    assertThat(logIn(shared, ravisPasskey).status()).isEqualTo(204);

    assertThat(shared.cookies.get("JSESSIONID")).isNotEqualTo(ashasSession);
    assertThat(shared.cookies).doesNotContainKey("XSRF-TOKEN");
    JSONObject me = shared.ready().get("/api/v1/auth/me").body();
    assertThat(me.getString("email")).isEqualTo(raviEmail);
    assertThat(me.getString("fullName")).isEqualTo("Ravi");
    assertThat(shared.get("/api/v1/accounts").raw()).isEqualTo("[]");
    assertThat(shared.get("/api/v1/accounts/" + ashas.id()).status()).isEqualTo(404);

    // Asha's session is over, not just replaced in this browser
    TestBrowser old = new TestBrowser(port);
    old.cookies.put("JSESSIONID", ashasSession);
    assertThat(old.get("/api/v1/auth/me").status()).isEqualTo(401);
  }

  @Test
  void logsInWithoutAnEarlierSessionAndMoreThanOnce() throws Exception {
    ClientPlatform passkey = device();
    enrol(customer(), passkey);
    for (int i = 0; i < 2; i++) {
      TestBrowser browser = new TestBrowser(port).ready();
      assertThat(logIn(browser, passkey).status()).isEqualTo(204);
      assertThat(browser.ready().get("/api/v1/accounts").status()).isEqualTo(200);
    }
  }

  @Test
  void enrollingNeedsThePassword() throws Exception {
    TestBrowser asha = customer();
    var wrong = asha.json("POST", PASSKEYS + "/options", "{\"password\":\"wrong\"}");
    assertThat(wrong.status()).isEqualTo(403);
    assertThat(wrong.code()).isEqualTo("REAUTHENTICATION_FAILED");
    assertThat(asha.json("POST", PASSKEYS + "/options", "{}").status()).isEqualTo(400);
    assertThat(new TestBrowser(port).ready().json("POST", PASSKEYS + "/options",
        "{\"password\":\"" + PASSWORD + "\"}").status()).isEqualTo(401);
  }

  @Test
  void aChallengeWorksOnce() throws Exception {
    TestBrowser asha = customer();
    ClientPlatform passkey = device();
    enrol(asha, passkey);
    TestBrowser browser = new TestBrowser(port).ready();
    String signed = sign(browser, passkey);
    assertThat(browser.json("POST", PASSKEYS + "/login", signed).status()).isEqualTo(204);
    var replayed = browser.ready().json("POST", PASSKEYS + "/login", signed);
    assertThat(replayed.status()).isEqualTo(401);
    assertThat(replayed.code()).isEqualTo("PASSKEY_REJECTED");

    // Nor does an answer to an earlier challenge count for a later one
    TestBrowser other = new TestBrowser(port).ready();
    String stale = sign(other, passkey);
    other.json("POST", PASSKEYS + "/login/options", "");
    assertThat(other.json("POST", PASSKEYS + "/login", stale).code())
        .isEqualTo("PASSKEY_REJECTED");
  }

  @Test
  void aRejectedPasskeyLeavesTheCurrentSessionAlone() throws Exception {
    TestBrowser asha = customer();
    ClientPlatform elsewhere = device();
    enrol(asha, elsewhere);
    elsewhere.setOrigin(new Origin("http://evil.example"));
    var rejected = logIn(asha, elsewhere);
    assertThat(rejected.status()).isEqualTo(401);
    assertThat(rejected.code()).isEqualTo("PASSKEY_REJECTED");
    assertThat(asha.get("/api/v1/auth/me").status()).isEqualTo(200);
  }

  @Test
  void aPasskeyCannotBeEnrolledForSomeoneWhoHasLeft() throws Exception {
    TestBrowser shared = customer();
    ClientPlatform passkey = device();
    String attestation = create(shared, passkey);
    String raviEmail = UUID.randomUUID() + "@example.test";
    shared.register("Ravi", raviEmail, PASSWORD);
    assertThat(shared.login(raviEmail, PASSWORD).status()).isEqualTo(204);
    assertThat(shared.ready().json("POST", PASSKEYS, attestation).code())
        .isEqualTo("PASSKEY_REJECTED");
  }

  private static ClientPlatform device() {
    ClientPlatform device = EmulatorUtil.createClientPlatform();
    device.setOrigin(new Origin("http://localhost:5173"));
    return device;
  }

  private static TestBrowser.Reply enrol(TestBrowser browser, ClientPlatform device)
      throws Exception {
    return browser.json("POST", PASSKEYS, create(browser, device));
  }

  private static TestBrowser.Reply logIn(TestBrowser browser, ClientPlatform device)
      throws Exception {
    return browser.json("POST", PASSKEYS + "/login", sign(browser, device));
  }

  private static String create(TestBrowser browser, ClientPlatform device) throws Exception {
    var reply = browser.json("POST", PASSKEYS + "/options",
        "{\"password\":\"" + PASSWORD + "\"}");
    assertThat(reply.status()).isEqualTo(200);
    JSONObject options = reply.body();
    assertThat(options.getJSONObject("authenticatorSelection").getString("userVerification"))
        .isEqualTo("required");
    JSONObject user = options.getJSONObject("user");
    var credential = device.create(new PublicKeyCredentialCreationOptions(
        new PublicKeyCredentialRpEntity(options.getJSONObject("rp").getString("id"),
            options.getJSONObject("rp").getString("name")),
        new PublicKeyCredentialUserEntity(decode(user.getString("id")), user.getString("name"),
            user.getString("displayName")),
        new DefaultChallenge(decode(options.getString("challenge"))),
        List.of(new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY,
            COSEAlgorithmIdentifier.ES256)),
        null, List.of(),
        new AuthenticatorSelectionCriteria(null, true, ResidentKeyRequirement.REQUIRED,
            UserVerificationRequirement.REQUIRED),
        null, null));
    return credential(credential.getRawId(), new JSONObject()
        .put("clientDataJSON", encode(credential.getResponse().getClientDataJSON()))
        .put("attestationObject", encode(credential.getResponse().getAttestationObject()))
        .put("transports", List.of("internal", "hybrid")));
  }

  private static String sign(TestBrowser browser, ClientPlatform device) throws Exception {
    JSONObject options = browser.json("POST", PASSKEYS + "/login/options", "").body();
    var credential = device.get(new PublicKeyCredentialRequestOptions(
        new DefaultChallenge(decode(options.getString("challenge"))), null,
        options.getString("rpId"), null, UserVerificationRequirement.REQUIRED, null));
    return credential(credential.getRawId(), new JSONObject()
        .put("clientDataJSON", encode(credential.getResponse().getClientDataJSON()))
        .put("authenticatorData", encode(credential.getResponse().getAuthenticatorData()))
        .put("signature", encode(credential.getResponse().getSignature())));
  }

  private static String credential(byte[] id, JSONObject response) {
    return new JSONObject()
        .put("id", encode(id)).put("rawId", encode(id)).put("type", "public-key")
        .put("authenticatorAttachment", "platform")
        .put("clientExtensionResults", new JSONObject())
        .put("response", response)
        .toString();
  }

  private static byte[] decode(String text) {
    return Base64.getUrlDecoder().decode(text);
  }

  private static String encode(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

}
