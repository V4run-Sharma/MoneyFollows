package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.accounts.AccountDirectory;
import io.github.v4runsharma.shared.CurrentUser;
import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import io.github.v4runsharma.shared.Role;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Shows each customer only their own side of a transaction. */
@Service
@Transactional(readOnly = true)
class TransactionQueryService {

  static final int MAX_LIMIT = 100;

  private final TransactionRepository transactions;
  private final TransactionEntryRepository entries;
  private final AccountDirectory directory;

  TransactionQueryService(TransactionRepository transactions, TransactionEntryRepository entries,
      AccountDirectory directory) {
    this.transactions = transactions;
    this.entries = entries;
    this.directory = directory;
  }

  /** A transaction between other people is reported as missing. */
  TransactionResponse get(UUID transactionId, CurrentUser user) {
    Transaction transaction = transactions.findWithEntries(transactionId)
        .orElseThrow(() -> new DomainException(ErrorCode.TRANSACTION_NOT_FOUND));
    List<UUID> accountIds =
        transaction.entries().stream().map(TransactionEntry::accountId).toList();
    Set<UUID> visible = user.role() == Role.ADMIN
        ? Set.copyOf(accountIds)
        : directory.ownedAmong(accountIds, user.customerId());
    if (visible.isEmpty()) {
      throw new DomainException(ErrorCode.TRANSACTION_NOT_FOUND);
    }
    Map<UUID, String> numbers = directory.numbersOf(accountIds);
    return new TransactionResponse(transaction.id(), transaction.type(),
        transaction.amount().amount().toPlainString(),
        transaction.amount().currency().getCurrencyCode(), transaction.description(),
        transaction.createdAt(),
        transaction.entries().stream()
            .map(e -> entry(e, numbers.get(e.accountId()), visible.contains(e.accountId())))
            .toList());
  }

  HistoryPage history(HistoryQuery query, CurrentUser user) {
    directory.requireReadable(query.accountId(), user);
    int limit = Math.min(query.limit(), MAX_LIMIT);
    // One row more than asked for shows whether there is another page
    List<TransactionEntry> found = entries.findBy(matching(query),
        q -> q.sortBy(Sort.by(Sort.Direction.DESC, "id")).limit(limit + 1).all());
    boolean more = found.size() > limit;
    List<TransactionEntry> page = more ? found.subList(0, limit) : found;
    return new HistoryPage(page.stream().map(HistoryPage.Item::of).toList(),
        more ? HistoryCursor.encode(page.getLast().id()) : null);
  }

  private static TransactionResponse.Entry entry(TransactionEntry entry, String accountNumber,
      boolean visible) {
    return visible
        ? new TransactionResponse.Entry(accountNumber, entry.direction(),
            entry.balanceAfter().amount().toPlainString())
        : new TransactionResponse.Entry(mask(accountNumber), entry.direction(), null);
  }

  private static String mask(String accountNumber) {
    int hidden = accountNumber.length() - 4;
    return "X".repeat(hidden) + accountNumber.substring(hidden);
  }

  /** Adds only the conditions in use. Postgres cannot infer the type of a null parameter. */
  private static Specification<TransactionEntry> matching(HistoryQuery query) {
    Long before = query.cursor() == null ? null : HistoryCursor.decode(query.cursor());
    return (entry, criteria, cb) -> {
      entry.fetch("transaction");
      List<Predicate> conditions = new ArrayList<>();
      conditions.add(cb.equal(entry.get("accountId"), query.accountId()));
      if (before != null) {
        conditions.add(cb.lessThan(entry.get("id"), before));
      }
      if (query.type() != null) {
        conditions.add(cb.equal(entry.get("transaction").get("type"), query.type()));
      }
      if (query.from() != null) {
        conditions.add(cb.greaterThanOrEqualTo(entry.get("createdAt"), query.from()));
      }
      if (query.to() != null) {
        conditions.add(cb.lessThan(entry.get("createdAt"), query.to()));
      }
      return cb.and(conditions.toArray(Predicate[]::new));
    };
  }

}
