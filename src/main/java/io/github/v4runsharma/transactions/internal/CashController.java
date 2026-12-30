package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.shared.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Only admins, acting as tellers, take in and pay out cash. */
@RestController
@RequestMapping("/api/v1/accounts/{accountId}")
@PreAuthorize("hasRole('ADMIN')")
class CashController {

  record CashRequest(
      @NotNull @Pattern(regexp = MoneyRequests.AMOUNT) String amount,
      @Nullable @Size(max = 140) @Pattern(regexp = MoneyRequests.DESCRIPTION)
      String description) {

    CashCommand toCommand(UUID accountId) {
      return new CashCommand(accountId, MoneyRequests.rupees(amount),
          MoneyRequests.clean(description));
    }

  }

  private final MoneyMovementService movements;
  private final TransactionQueryService queries;

  CashController(MoneyMovementService movements, TransactionQueryService queries) {
    this.movements = movements;
    this.queries = queries;
  }

  @PostMapping("/deposits")
  ResponseEntity<TransactionResponse> deposit(@PathVariable UUID accountId,
      @RequestHeader(name = MoneyRequests.IDEMPOTENCY_KEY, required = false) @Nullable String key,
      @Valid @RequestBody CashRequest request,
      @AuthenticationPrincipal(expression = "currentUser") CurrentUser user) {
    MovementResult result = movements.deposit(request.toCommand(accountId), user,
        MoneyRequests.requireKey(key));
    return MoneyRequests.respond(result, queries.get(result.transactionId(), user));
  }

  @PostMapping("/withdrawals")
  ResponseEntity<TransactionResponse> withdraw(@PathVariable UUID accountId,
      @RequestHeader(name = MoneyRequests.IDEMPOTENCY_KEY, required = false) @Nullable String key,
      @Valid @RequestBody CashRequest request,
      @AuthenticationPrincipal(expression = "currentUser") CurrentUser user) {
    MovementResult result = movements.withdraw(request.toCommand(accountId), user,
        MoneyRequests.requireKey(key));
    return MoneyRequests.respond(result, queries.get(result.transactionId(), user));
  }

}
