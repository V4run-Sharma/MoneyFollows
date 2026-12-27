package io.github.v4runsharma.identity.internal;

import io.github.v4runsharma.customers.Customers;
import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import io.github.v4runsharma.shared.Role;
import java.time.Clock;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class RegistrationService {

  private final Customers customers;
  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final Clock clock;

  RegistrationService(Customers customers, UserRepository users, PasswordEncoder passwords,
      Clock clock) {
    this.customers = customers;
    this.users = users;
    this.passwords = passwords;
    this.clock = clock;
  }

  @Transactional
  public void register(String fullName, String email, String password) {
    String address = Emails.normalize(email);
    String hash = passwords.encode(password);
    try {
      UUID customerId = customers.create(fullName.strip(), address);
      users.saveAndFlush(new User(address, hash, Role.CUSTOMER, customerId, clock.instant()));
    } catch (DataIntegrityViolationException ex) {
      // Input is validated first, so only a unique email can fail here
      throw new DomainException(ErrorCode.EMAIL_TAKEN);
    }
  }

}
