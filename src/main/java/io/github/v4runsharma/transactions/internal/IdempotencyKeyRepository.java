package io.github.v4runsharma.transactions.internal;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, IdempotencyKey.Key> {

  /**
   * Waits if another request is using the same key right now.
   *
   * @return 0 if the key was used before
   */
  @Modifying
  @Query(nativeQuery = true, value = """
      INSERT INTO idempotency_keys (user_id, idempotency_key, operation, request_hash, created_at)
      VALUES (:userId, :key, :operation, :hash, :now)
      ON CONFLICT (user_id, idempotency_key) DO NOTHING
      """)
  int claim(UUID userId, String key, String operation, String hash, Instant now);

  /** Flushes first, because the transaction must be in the database before a key points to it. */
  @Modifying(flushAutomatically = true)
  @Query("""
      update IdempotencyKey k set k.transactionId = :transactionId
      where k.userId = :userId and k.key = :key
      """)
  int complete(UUID userId, String key, UUID transactionId);

}
