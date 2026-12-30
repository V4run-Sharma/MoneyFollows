package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.shared.CurrentUser;
import io.github.v4runsharma.transactions.TransactionType;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class TransactionController {

  private final TransactionQueryService queries;

  TransactionController(TransactionQueryService queries) {
    this.queries = queries;
  }

  @GetMapping("/transactions/{id}")
  TransactionResponse get(@PathVariable UUID id,
      @AuthenticationPrincipal(expression = "currentUser") CurrentUser user) {
    return queries.get(id, user);
  }

  @GetMapping("/accounts/{accountId}/transactions")
  HistoryPage history(@PathVariable UUID accountId,
      @RequestParam @Nullable TransactionType type,
      @RequestParam @Nullable Instant from,
      @RequestParam @Nullable Instant to,
      @RequestParam @Nullable String cursor,
      @RequestParam(defaultValue = "20") @Min(1) int limit,
      @AuthenticationPrincipal(expression = "currentUser") CurrentUser user) {
    return queries.history(new HistoryQuery(accountId, type, from, to, cursor, limit), user);
  }

}
