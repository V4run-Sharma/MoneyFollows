package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Shares the money's transaction, so a request that fails gives its key back. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
class IdempotencyService {

  private final IdempotencyKeyRepository keys;
  private final Clock clock;

  IdempotencyService(IdempotencyKeyRepository keys, Clock clock) {
    this.keys = keys;
    this.clock = clock;
  }

  /** @return the original transaction if this request was already carried out */
  Optional<UUID> claim(UUID userId, String key, Operation operation, String hash) {
    if (keys.claim(userId, key, operation.name(), hash, clock.instant()) == 1) {
      return Optional.empty();
    }
    IdempotencyKey used = keys.findById(new IdempotencyKey.Key(userId, key)).orElseThrow();
    if (!used.isFor(operation, hash)) {
      throw new DomainException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
    }
    return Optional.of(used.transactionId());
  }

  void complete(UUID userId, String key, UUID transactionId) {
    if (keys.complete(userId, key, transactionId) != 1) {
      throw new IllegalStateException("The idempotency key was not claimed");
    }
  }

}
