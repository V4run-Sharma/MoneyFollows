package io.github.v4runsharma.identity.internal;

import com.webauthn4j.util.exception.WebAuthnException;
import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.webauthn.api.AuthenticatorAssertionResponse;
import org.springframework.security.web.webauthn.api.AuthenticatorAttestationResponse;
import org.springframework.security.web.webauthn.api.PublicKeyCredential;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialCreationOptions;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialRequestOptions;
import org.springframework.security.web.webauthn.management.ImmutablePublicKeyCredentialCreationOptionsRequest;
import org.springframework.security.web.webauthn.management.ImmutablePublicKeyCredentialRequestOptionsRequest;
import org.springframework.security.web.webauthn.management.ImmutableRelyingPartyRegistrationRequest;
import org.springframework.security.web.webauthn.management.RelyingPartyAuthenticationRequest;
import org.springframework.security.web.webauthn.management.RelyingPartyPublicKey;
import org.springframework.security.web.webauthn.management.WebAuthnRelyingPartyOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Passkeys for logging in and for switching between people on one device. */
@Service
class PasskeyService {

  private static final Logger log = LoggerFactory.getLogger(PasskeyService.class);

  private final WebAuthnRelyingPartyOperations operations;
  private final UserRepository users;

  PasskeyService(WebAuthnRelyingPartyOperations operations, UserRepository users) {
    this.operations = operations;
    this.users = users;
  }

  @Transactional(readOnly = true)
  PublicKeyCredentialCreationOptions creationOptions(Authentication user) {
    return operations.createPublicKeyCredentialCreationOptions(
        new ImmutablePublicKeyCredentialCreationOptionsRequest(user));
  }

  @Transactional
  void enrol(UUID userId, PublicKeyCredentialCreationOptions options,
      PublicKeyCredential<AuthenticatorAttestationResponse> credential) {
    // Someone else may have logged in on this session since the options were made
    if (!UserHandles.of(userId).equals(options.getUser().getId())) {
      throw new DomainException(ErrorCode.PASSKEY_REJECTED);
    }
    try {
      operations.registerCredential(new ImmutableRelyingPartyRegistrationRequest(options,
          new RelyingPartyPublicKey(credential, "passkey")));
    } catch (WebAuthnException | IllegalArgumentException ex) {
      throw rejected(ex);
    }
  }

  /** Names no user, so the browser offers every passkey it has for this site. */
  PublicKeyCredentialRequestOptions requestOptions() {
    return operations.createCredentialRequestOptions(
        new ImmutablePublicKeyCredentialRequestOptionsRequest(null));
  }

  @Transactional
  UserPrincipal authenticate(PublicKeyCredentialRequestOptions options,
      PublicKeyCredential<AuthenticatorAssertionResponse> credential) {
    try {
      var owner = operations.authenticate(
          new RelyingPartyAuthenticationRequest(options, credential));
      return new UserPrincipal(users.findById(UserHandles.toUserId(owner.getId())).orElseThrow());
    } catch (WebAuthnException | IllegalArgumentException ex) {
      throw rejected(ex);
    }
  }

  private static DomainException rejected(RuntimeException ex) {
    log.info("Rejected a passkey: {}", ex.toString());
    return new DomainException(ErrorCode.PASSKEY_REJECTED);
  }

}
