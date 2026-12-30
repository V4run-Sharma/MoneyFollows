package io.github.v4runsharma.identity.internal;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface UserRepository extends JpaRepository<User, UUID> {

  Optional<User> findByEmail(String email);

  boolean existsByEmail(String email);

  @Query("select u.passwordHash from User u where u.id = :userId")
  Optional<String> findPasswordHash(UUID userId);

  /**
   * Counts one password check, and locks further ones for 15 minutes on the fifth in a row.
   *
   * @return 0 if checks are locked
   */
  @Transactional
  @Modifying
  @Query(nativeQuery = true, value = """
      UPDATE users
      SET failed_verifications =
            CASE WHEN verification_locked_until IS NULL THEN failed_verifications + 1 ELSE 1 END,
          verification_locked_until =
            CASE WHEN verification_locked_until IS NULL AND failed_verifications + 1 >= 5
                 THEN CAST(:now AS timestamptz) + INTERVAL '15 minutes' END
      WHERE id = :userId
        AND (verification_locked_until IS NULL OR verification_locked_until <= :now)
      """)
  int countVerification(UUID userId, Instant now);

  @Transactional
  @Modifying
  @Query(nativeQuery = true, value = """
      UPDATE users SET failed_verifications = 0, verification_locked_until = NULL
      WHERE id = :userId
      """)
  void resetVerifications(UUID userId);

  @Query(nativeQuery = true,
      value = "SELECT verification_locked_until FROM users WHERE id = :userId")
  Optional<Instant> findVerificationLockedUntil(UUID userId);

}
