package io.github.v4runsharma.identity.internal;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.security.web.webauthn.api.Bytes;
import org.springframework.security.web.webauthn.api.CredentialRecord;
import org.springframework.security.web.webauthn.management.UserCredentialRepository;
import org.springframework.stereotype.Component;

/** Lets Spring Security keep passkeys in our own table. */
@Component
class PasskeyStore implements UserCredentialRepository {

  private final PasskeyRepository passkeys;

  PasskeyStore(PasskeyRepository passkeys) {
    this.passkeys = passkeys;
  }

  @Override
  public void save(CredentialRecord record) {
    Passkey passkey = passkeys.findByCredentialId(record.getCredentialId().getBytes())
        .orElseGet(() -> new Passkey(UserHandles.toUserId(record.getUserEntityUserId()), record));
    passkey.update(record);
    passkeys.save(passkey);
  }

  @Override
  public @Nullable CredentialRecord findByCredentialId(Bytes credentialId) {
    return passkeys.findByCredentialId(credentialId.getBytes()).map(Passkey::toRecord)
        .orElse(null);
  }

  @Override
  public List<CredentialRecord> findByUserId(Bytes userHandle) {
    return passkeys.findByUserId(UserHandles.toUserId(userHandle)).stream()
        .map(Passkey::toRecord)
        .toList();
  }

  @Override
  public void delete(Bytes credentialId) {
    passkeys.findByCredentialId(credentialId.getBytes()).ifPresent(passkeys::delete);
  }

}
