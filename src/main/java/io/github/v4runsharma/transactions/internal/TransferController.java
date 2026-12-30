package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.identity.TransferVerifier;
import io.github.v4runsharma.shared.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.hibernate.validator.constraints.LuhnCheck;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transfers")
class TransferController {

  record TransferRequest(
      @NotNull UUID fromAccountId,
      @NotNull @Pattern(regexp = "\\d{12}") @LuhnCheck String toAccountNumber,
      @NotNull @Pattern(regexp = MoneyRequests.AMOUNT) String amount,
      @Nullable @Size(max = 140) @Pattern(regexp = MoneyRequests.DESCRIPTION)
      String description,
      @NotEmpty String password) {

    TransferCommand toCommand() {
      return new TransferCommand(fromAccountId, toAccountNumber, MoneyRequests.rupees(amount),
          MoneyRequests.clean(description));
    }

    @Override
    public String toString() {
      return "TransferRequest[password hidden]";
    }

  }

  private final TransferVerifier verifier;
  private final MoneyMovementService movements;
  private final TransactionQueryService queries;

  TransferController(TransferVerifier verifier, MoneyMovementService movements,
      TransactionQueryService queries) {
    this.verifier = verifier;
    this.movements = movements;
    this.queries = queries;
  }

  @PostMapping
  @PreAuthorize("hasRole('CUSTOMER')")
  ResponseEntity<TransactionResponse> create(@Valid @RequestBody TransferRequest request,
      @RequestHeader(name = MoneyRequests.IDEMPOTENCY_KEY, required = false) @Nullable String key,
      @AuthenticationPrincipal(expression = "currentUser") CurrentUser user) {
    String validKey = MoneyRequests.requireKey(key);
    // Hashing is slow on purpose, so it must finish before any account is locked
    verifier.verify(user.userId(), request.password());
    MovementResult result = movements.transfer(request.toCommand(), user, validKey);
    return MoneyRequests.respond(result, queries.get(result.transactionId(), user));
  }

}
