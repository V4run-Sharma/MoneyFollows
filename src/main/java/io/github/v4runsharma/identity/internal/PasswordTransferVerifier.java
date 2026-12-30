package io.github.v4runsharma.identity.internal;

import io.github.v4runsharma.identity.TransferVerifier;
import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Stream;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Each repository call runs in its own short transaction, so no database lock or connection is
 * held while the password is hashed.
 *
 * <p>The count in the database is what limits guesses, also across instances. Within an instance
 * one user's checks take turns as well. Otherwise five correct ones at the same moment would all
 * be counted before the first could reset the count, and would lock the user out.
 */
@Service
class PasswordTransferVerifier implements TransferVerifier {

  private static final Duration MAX_WAIT = Duration.ofSeconds(5);

  /** Users share these. Two who meet on the same one only wait a little longer. */
  private final ReentrantLock[] turns =
      Stream.generate(() -> new ReentrantLock(true)).limit(256).toArray(ReentrantLock[]::new);

  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final Clock clock;

  PasswordTransferVerifier(UserRepository users, PasswordEncoder passwords, Clock clock) {
    this.users = users;
    this.passwords = passwords;
    this.clock = clock;
  }

  @Override
  @Transactional(propagation = Propagation.NEVER)
  public void verify(UUID userId, String password) {
    ReentrantLock turn = turns[Math.floorMod(userId.hashCode(), turns.length)];
    if (!acquire(turn)) {
      throw new DomainException(ErrorCode.BUSY, Duration.ofSeconds(1));
    }
    try {
      check(userId, password);
    } finally {
      turn.unlock();
    }
  }

  private static boolean acquire(ReentrantLock turn) {
    try {
      return turn.tryLock(MAX_WAIT.toMillis(), TimeUnit.MILLISECONDS);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      return false;
    }
  }

  private void check(UUID userId, String password) {
    Instant now = clock.instant();
    // Counted before comparing, so that parallel guesses cannot get past the limit
    if (users.countVerification(userId, now) == 0) {
      throw new DomainException(ErrorCode.VERIFICATION_LOCKED, lockedFor(userId, now));
    }
    if (!passwords.matches(password, users.findPasswordHash(userId).orElseThrow())) {
      throw new DomainException(ErrorCode.REAUTHENTICATION_FAILED);
    }
    users.resetVerifications(userId);
  }

  private Duration lockedFor(UUID userId, Instant now) {
    return users.findVerificationLockedUntil(userId)
        .map(until -> Duration.between(now, until))
        .orElse(Duration.ZERO);
  }

}
