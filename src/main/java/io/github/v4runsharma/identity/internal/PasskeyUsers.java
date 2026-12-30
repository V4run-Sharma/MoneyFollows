package io.github.v4runsharma.identity.internal;

import io.github.v4runsharma.customers.Customers;
import org.jspecify.annotations.Nullable;
import org.springframework.security.web.webauthn.api.Bytes;
import org.springframework.security.web.webauthn.api.ImmutablePublicKeyCredentialUserEntity;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialUserEntity;
import org.springframework.security.web.webauthn.management.PublicKeyCredentialUserEntityRepository;
import org.springframework.stereotype.Component;

/** Shows our users to Spring Security in the form that passkeys need. */
@Component
class PasskeyUsers implements PublicKeyCredentialUserEntityRepository {

  private final UserRepository users;
  private final Customers customers;

  PasskeyUsers(UserRepository users, Customers customers) {
    this.users = users;
    this.customers = customers;
  }

  @Override
  public @Nullable PublicKeyCredentialUserEntity findById(Bytes handle) {
    return users.findById(UserHandles.toUserId(handle)).map(this::entity).orElse(null);
  }

  @Override
  public @Nullable PublicKeyCredentialUserEntity findByUsername(String email) {
    return users.findByEmail(email).map(this::entity).orElse(null);
  }

  @Override
  public void save(PublicKeyCredentialUserEntity user) {
    throw new UnsupportedOperationException("Users are created by registration only");
  }

  @Override
  public void delete(Bytes handle) {
    throw new UnsupportedOperationException("Users are never deleted");
  }

  /** The browser shows both names when it asks which passkey to use. */
  private PublicKeyCredentialUserEntity entity(User user) {
    String fullName = user.customerId() == null
        ? user.email()
        : customers.get(user.customerId()).fullName();
    return ImmutablePublicKeyCredentialUserEntity.builder()
        .id(UserHandles.of(user.id()))
        .name(user.email())
        .displayName(fullName)
        .build();
  }

}
