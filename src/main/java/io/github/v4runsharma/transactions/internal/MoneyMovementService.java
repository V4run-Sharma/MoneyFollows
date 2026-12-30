package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.accounts.AccountDirectory;
import io.github.v4runsharma.shared.CurrentUser;
import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import io.github.v4runsharma.shared.Role;
import io.github.v4runsharma.transactions.TransactionType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs each movement from start to finish in one database transaction, so it happens completely
 * or not at all.
 */
@Service
@Transactional
class MoneyMovementService {

  private final IdempotencyService idempotency;
  private final AccountDirectory directory;
  private final PostingService posting;

  MoneyMovementService(IdempotencyService idempotency, AccountDirectory directory,
      PostingService posting) {
    this.idempotency = idempotency;
    this.directory = directory;
    this.posting = posting;
  }

  MovementResult deposit(CashCommand command, CurrentUser user, String key) {
    return moveCash(Operation.DEPOSIT, TransactionType.DEPOSIT,
        PostingLine.credit(command.accountId()), command, user, key);
  }

  MovementResult withdraw(CashCommand command, CurrentUser user, String key) {
    return moveCash(Operation.WITHDRAWAL, TransactionType.WITHDRAWAL,
        PostingLine.debit(command.accountId()), command, user, key);
  }

  /** Verify the user's password first, outside this transaction. */
  MovementResult transfer(TransferCommand command, CurrentUser user, String key) {
    Optional<UUID> earlier =
        idempotency.claim(user.userId(), key, Operation.TRANSFER, command.hash());
    if (earlier.isPresent()) {
      return MovementResult.replayed(earlier.get());
    }

    // Safe before locking, because an account's owner and number never change
    directory.requireOwned(command.fromAccountId(), user.customerId());
    UUID toAccountId = directory.idOf(command.toAccountNumber());
    if (toAccountId.equals(command.fromAccountId())) {
      throw new DomainException(ErrorCode.SAME_ACCOUNT);
    }

    UUID transactionId = posting.post(new PostingCommand(TransactionType.TRANSFER,
        command.amount(), command.description(), user.userId(),
        List.of(PostingLine.debit(command.fromAccountId()), PostingLine.credit(toAccountId))));
    idempotency.complete(user.userId(), key, transactionId);
    return MovementResult.created(transactionId);
  }

  private MovementResult moveCash(Operation operation, TransactionType type, PostingLine line,
      CashCommand command, CurrentUser user, String key) {
    if (user.role() != Role.ADMIN) {
      throw new DomainException(ErrorCode.FORBIDDEN);
    }
    Optional<UUID> earlier =
        idempotency.claim(user.userId(), key, operation, command.hash(operation));
    if (earlier.isPresent()) {
      return MovementResult.replayed(earlier.get());
    }
    UUID transactionId = posting.post(new PostingCommand(type, command.amount(),
        command.description(), user.userId(), List.of(line)));
    idempotency.complete(user.userId(), key, transactionId);
    return MovementResult.created(transactionId);
  }

}
