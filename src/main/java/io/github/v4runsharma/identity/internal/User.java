package io.github.v4runsharma.identity.internal;

import io.github.v4runsharma.shared.Role;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "users")
class User {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  private String email;
  private String passwordHash;

  @Enumerated(EnumType.STRING)
  private Role role;

  private UUID customerId;
  private Instant createdAt;

  protected User() {}

  User(String email, String passwordHash, Role role, @Nullable UUID customerId,
      Instant createdAt) {
    this.email = email;
    this.passwordHash = passwordHash;
    this.role = role;
    this.customerId = customerId;
    this.createdAt = createdAt;
  }

  UUID id() {
    return id;
  }

  String email() {
    return email;
  }

  String passwordHash() {
    return passwordHash;
  }

  Role role() {
    return role;
  }

  @Nullable UUID customerId() {
    return customerId;
  }

}
