package io.github.v4runsharma.identity.internal;

import io.github.v4runsharma.customers.Customers;
import io.github.v4runsharma.shared.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Login and logout are handled by Spring Security, see {@link SecurityConfig}. */
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

  private final RegistrationService registration;
  private final Customers customers;

  AuthController(RegistrationService registration, Customers customers) {
    this.registration = registration;
    this.customers = customers;
  }

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  void register(@Valid @RequestBody RegisterRequest request) {
    registration.register(request.fullName(), request.email(), request.password());
  }

  @GetMapping("/me")
  MeResponse me(@AuthenticationPrincipal UserPrincipal principal) {
    CurrentUser user = principal.getCurrentUser();
    UUID customerId = user.customerId();
    String fullName = customerId == null ? null : customers.get(customerId).fullName();
    return new MeResponse(principal.getUsername(), user.role(), fullName);
  }

}
