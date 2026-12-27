package io.github.v4runsharma.accounts.internal;

import io.github.v4runsharma.shared.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
class AccountController {

  record OpenAccountRequest(@NotNull AccountType type) {}

  record StatusRequest(@NotNull AccountStatus status) {}

  private final AccountService accounts;

  AccountController(AccountService accounts) {
    this.accounts = accounts;
  }

  @PostMapping
  @PreAuthorize("hasRole('CUSTOMER')")
  ResponseEntity<AccountResponse> open(@Valid @RequestBody OpenAccountRequest request,
      @AuthenticationPrincipal(expression = "currentUser") CurrentUser user) {
    AccountResponse account = accounts.open(request.type(), user);
    return ResponseEntity.created(URI.create("/api/v1/accounts/" + account.id())).body(account);
  }

  @GetMapping
  List<AccountResponse> list(@RequestParam @Nullable String accountNumber,
      @AuthenticationPrincipal(expression = "currentUser") CurrentUser user) {
    return accounts.list(accountNumber, user);
  }

  @GetMapping("/{id}")
  AccountResponse get(@PathVariable UUID id,
      @AuthenticationPrincipal(expression = "currentUser") CurrentUser user) {
    return accounts.get(id, user);
  }

  @PatchMapping("/{id}/status")
  @PreAuthorize("hasRole('ADMIN')")
  AccountResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody StatusRequest request,
      @AuthenticationPrincipal(expression = "currentUser") CurrentUser user) {
    return accounts.changeStatus(id, request.status(), user);
  }

}
