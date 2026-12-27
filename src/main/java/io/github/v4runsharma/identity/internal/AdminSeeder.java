package io.github.v4runsharma.identity.internal;

import io.github.v4runsharma.shared.Role;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first admin, only when both admin properties are set. */
@Component
class AdminSeeder implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final Clock clock;
  private final String email;
  private final String password;

  AdminSeeder(UserRepository users, PasswordEncoder passwords, Clock clock,
      @Value("${moneyfollows.admin.email:}") String email,
      @Value("${moneyfollows.admin.password:}") String password) {
    this.users = users;
    this.passwords = passwords;
    this.clock = clock;
    this.email = email;
    this.password = password;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (email.isBlank() || password.isBlank()) {
      return;
    }
    int bytes = password.getBytes(StandardCharsets.UTF_8).length;
    if (password.length() < 12 || bytes > 72) {
      throw new IllegalStateException(
          "moneyfollows.admin.password must be 12 characters to 72 bytes long");
    }
    String address = Emails.normalize(email);
    if (users.existsByEmail(address)) {
      return;
    }
    users.save(new User(address, passwords.encode(password), Role.ADMIN, null, clock.instant()));
    log.info("Created the admin user");
  }

}
