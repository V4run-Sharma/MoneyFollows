package io.github.v4runsharma.identity.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.hibernate.annotations.UuidGenerator;
import org.springframework.security.web.webauthn.api.AuthenticatorTransport;
import org.springframework.security.web.webauthn.api.Bytes;
import org.springframework.security.web.webauthn.api.CredentialRecord;
import org.springframework.security.web.webauthn.api.ImmutableCredentialRecord;
import org.springframework.security.web.webauthn.api.ImmutablePublicKeyCose;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialType;

/** The public half of a key pair. The private half and the biometrics never leave the device. */
@Entity
@Table(name = "passkeys")
class Passkey {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  private UUID userId;
  private byte[] credentialId;
  private byte[] publicKey;
  private byte[] attestationObject;
  private long signatureCount;
  private String transports;
  private boolean backupEligible;
  private boolean backedUp;
  private Instant createdAt;
  private Instant lastUsedAt;

  protected Passkey() {}

  Passkey(UUID userId, CredentialRecord record) {
    this.userId = userId;
    this.credentialId = record.getCredentialId().getBytes();
    this.publicKey = record.getPublicKey().getBytes();
    this.attestationObject = record.getAttestationObject().getBytes();
    this.transports = record.getTransports().stream()
        .map(AuthenticatorTransport::getValue)
        .sorted()
        .collect(Collectors.joining(","));
    this.backupEligible = record.isBackupEligible();
    this.createdAt = record.getCreated();
    update(record);
  }

  /** What may change each time the passkey is used. */
  final void update(CredentialRecord record) {
    this.signatureCount = record.getSignatureCount();
    this.backedUp = record.isBackupState();
    this.lastUsedAt = record.getLastUsed();
  }

  CredentialRecord toRecord() {
    return ImmutableCredentialRecord.builder()
        .credentialType(PublicKeyCredentialType.PUBLIC_KEY)
        .credentialId(new Bytes(credentialId))
        .userEntityUserId(UserHandles.of(userId))
        .publicKey(new ImmutablePublicKeyCose(publicKey))
        .attestationObject(new Bytes(attestationObject))
        .signatureCount(signatureCount)
        .transports(transportSet())
        // Registration requires a biometric or the device PIN, so this is always true
        .uvInitialized(true)
        .backupEligible(backupEligible)
        .backupState(backedUp)
        .label("")
        .created(createdAt)
        .lastUsed(lastUsedAt)
        .build();
  }

  private Set<AuthenticatorTransport> transportSet() {
    return Arrays.stream(transports.split(","))
        .filter(name -> !name.isEmpty())
        .map(AuthenticatorTransport::valueOf)
        .collect(Collectors.toSet());
  }

}
