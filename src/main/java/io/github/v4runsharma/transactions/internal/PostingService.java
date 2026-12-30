package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.accounts.AccountPostings;
import io.github.v4runsharma.shared.Money;
import io.github.v4runsharma.transactions.TransactionPosted;
import java.time.Clock;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The only code that changes balances. Stage 3 changes what is inside, not its callers. */
@Service
class PostingService {

  private final AccountPostings accounts;
  private final TransactionRepository transactions;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  PostingService(AccountPostings accounts, TransactionRepository transactions,
      ApplicationEventPublisher events, Clock clock) {
    this.accounts = accounts;
    this.transactions = transactions;
    this.events = events;
    this.clock = clock;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  UUID post(PostingCommand command) {
    accounts.lock(command.accountIds());

    Transaction transaction = Transaction.of(command, clock.instant());
    for (PostingLine line : command.lines()) {
      Money balanceAfter = switch (line.direction()) {
        case DEBIT -> accounts.debit(line.accountId(), command.amount());
        case CREDIT -> accounts.credit(line.accountId(), command.amount());
      };
      transaction.addEntry(line, command.amount(), balanceAfter);
    }

    UUID id = transactions.save(transaction).id();
    events.publishEvent(new TransactionPosted(id, command.type(), command.amount()));
    return id;
  }

}
