package io.github.v4runsharma.identity.internal;

import static io.github.v4runsharma.Parallel.together;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.v4runsharma.TestcontainersConfiguration;
import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import io.github.v4runsharma.shared.Role;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PasswordTransferVerifierIT {

  @Autowired
  UserRepository users;

  @Autowired
  PasswordEncoder passwords;

  @Autowired
  Clock clock;

  /** Separate verifiers do not take turns, just like separate instances of the application. */
  @Test
  void theDatabaseLimitsGuessesAcrossInstances() throws Exception {
    UUID userId = users.save(new User(UUID.randomUUID() + "@example.test",
        passwords.encode("the-right-password"), Role.ADMIN, null, clock.instant())).id();
    var codes = together(20, _ -> {
      var verifier = new PasswordTransferVerifier(users, passwords, clock);
      return () -> {
        try {
          verifier.verify(userId, "wrong");
          return null;
        } catch (DomainException ex) {
          return ex.code();
        }
      };
    });
    assertThat(codes).filteredOn(ErrorCode.REAUTHENTICATION_FAILED::equals).hasSize(5);
    assertThat(codes).filteredOn(ErrorCode.VERIFICATION_LOCKED::equals).hasSize(15);
  }

}
