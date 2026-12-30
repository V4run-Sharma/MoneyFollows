package io.github.v4runsharma.transactions.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Written only by the queries in {@link IdempotencyKeyRepository}, which need SQL. */
@Entity
@IdClass(IdempotencyKey.Key.class)
@Table(name = "idempotency_keys")
class IdempotencyKey {

  record Key(UUID userId, String key) implements Serializable {}

  @Id
  private UUID userId;

  @Id
  @Column(name = "idempotency_key")
  private String key;

  @Enumerated(EnumType.STRING)
  private Operation operation;

  private String requestHash;
  private UUID transactionId;
  private Instant createdAt;

  protected IdempotencyKey() {}

  boolean isFor(Operation operation, String requestHash) {
    return this.operation == operation && this.requestHash.equals(requestHash);
  }

  @Nullable UUID transactionId() {
    return transactionId;
  }

}
