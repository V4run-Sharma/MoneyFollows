package io.github.v4runsharma.identity.internal;

import io.github.v4runsharma.identity.TransferVerifier;
import io.github.v4runsharma.shared.CurrentUser;
import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.webauthn.api.AuthenticatorAssertionResponse;
import org.springframework.security.web.webauthn.api.AuthenticatorAttestationResponse;
import org.springframework.security.web.webauthn.api.PublicKeyCredential;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialCreationOptions;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialRequestOptions;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Each step has two calls: get a challenge, then send back what the device signed. A challenge
 * stays in the session and works once.
 */
@RestController
@RequestMapping("/api/v1/auth/passkeys")
class PasskeyController {

  record EnrolRequest(@NotEmpty String password) {

    @Override
    public String toString() {
      return "EnrolRequest[password hidden]";
    }

  }

  private static final String CREATION_OPTIONS = "passkeyCreationOptions";
  private static final String REQUEST_OPTIONS = "passkeyRequestOptions";

  private final PasskeyService passkeys;
  private final TransferVerifier verifier;
  private final SecurityContextRepository sessions = new HttpSessionSecurityContextRepository();
  private final CsrfTokenRepository csrfTokens = CookieCsrfTokenRepository.withHttpOnlyFalse();

  PasskeyController(PasskeyService passkeys, TransferVerifier verifier) {
    this.passkeys = passkeys;
    this.verifier = verifier;
  }

  /** Needs the password, or a stolen session could add a passkey and keep its access. */
  @PostMapping("/options")
  PublicKeyCredentialCreationOptions creationOptions(@Valid @RequestBody EnrolRequest request,
      @AuthenticationPrincipal(expression = "currentUser") CurrentUser user,
      Authentication authentication, HttpSession session) {
    verifier.verify(user.userId(), request.password());
    PublicKeyCredentialCreationOptions options = passkeys.creationOptions(authentication);
    session.setAttribute(CREATION_OPTIONS, options);
    return options;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  void enrol(@RequestBody PublicKeyCredential<AuthenticatorAttestationResponse> credential,
      @AuthenticationPrincipal(expression = "currentUser") CurrentUser user,
      HttpServletRequest request) {
    passkeys.enrol(user.userId(),
        take(request, CREATION_OPTIONS, PublicKeyCredentialCreationOptions.class), credential);
  }

  @PostMapping("/login/options")
  PublicKeyCredentialRequestOptions requestOptions(HttpSession session) {
    PublicKeyCredentialRequestOptions options = passkeys.requestOptions();
    session.setAttribute(REQUEST_OPTIONS, options);
    return options;
  }

  /** Also switches users: the old session ends, and nothing in it reaches the new one. */
  @PostMapping("/login")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void login(@RequestBody PublicKeyCredential<AuthenticatorAssertionResponse> credential,
      HttpServletRequest request, HttpServletResponse response) {
    UserPrincipal user = passkeys.authenticate(
        take(request, REQUEST_OPTIONS, PublicKeyCredentialRequestOptions.class), credential);
    user.eraseCredentials();
    request.getSession().invalidate();

    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(
        UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
    SecurityContextHolder.setContext(context);
    sessions.saveContext(context, request, response);
    // As after a password login, the client must fetch a new CSRF token
    csrfTokens.saveToken(null, request, response);
  }

  private static <T> T take(HttpServletRequest request, String name, Class<T> type) {
    @Nullable HttpSession session = request.getSession(false);
    Object options = session == null ? null : session.getAttribute(name);
    if (options == null) {
      throw new DomainException(ErrorCode.PASSKEY_REJECTED);
    }
    session.removeAttribute(name);
    return type.cast(options);
  }

}
