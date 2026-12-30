package io.github.v4runsharma.identity.internal;

import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.webauthn.api.AuthenticatorSelectionCriteria;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialRpEntity;
import org.springframework.security.web.webauthn.api.ResidentKeyRequirement;
import org.springframework.security.web.webauthn.api.UserVerificationRequirement;
import org.springframework.security.web.webauthn.jackson.WebauthnJacksonModule;
import org.springframework.security.web.webauthn.management.WebAuthnRelyingPartyOperations;
import org.springframework.security.web.webauthn.management.Webauthn4JRelyingPartyOperations;
import tools.jackson.databind.JacksonModule;

@Configuration(proxyBeanMethods = false)
class PasskeyConfig {

  /** Requires a biometric or the device PIN, because the passkey replaces the password. */
  @Bean
  WebAuthnRelyingPartyOperations passkeyOperations(PasskeyUsers users, PasskeyStore store,
      @Value("${moneyfollows.passkeys.domain}") String domain,
      @Value("${moneyfollows.passkeys.origins}") Set<String> origins) {
    var operations = new Webauthn4JRelyingPartyOperations(users, store,
        PublicKeyCredentialRpEntity.builder().id(domain).name("MoneyFollows").build(), origins);
    operations.setCustomizeCreationOptions(options -> options
        .authenticatorSelection(AuthenticatorSelectionCriteria.builder()
            // Kept on the device, so that logging in needs no email first
            .residentKey(ResidentKeyRequirement.REQUIRED)
            .userVerification(UserVerificationRequirement.REQUIRED)
            .build()));
    operations.setCustomizeRequestOptions(options -> options
        .userVerification(UserVerificationRequirement.REQUIRED));
    return operations;
  }

  /** Spring Boot adds this to its JSON mapper, so controllers can use the WebAuthn types. */
  @Bean
  JacksonModule webauthnJacksonModule() {
    return new WebauthnJacksonModule();
  }

}
