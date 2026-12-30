# Stage 1: Low-Level Design

How each part is built. Related: [HLD](HLD.md) · [ERD](ERD.md) · [UML](UML.md)

Paths below are under `io.github.v4runsharma`. Imports are left out of the code.

## 1. Packages

```text
shared/                      Money, CurrentUser, Role, DomainException, ApiExceptionHandler,
                             RequestIdFilter
customers/                   Customers (interface), CustomerView
  internal/                  Customer, CustomerRepository, CustomerService
identity/                    TransferVerifier (interface)
  internal/                  PasswordTransferVerifier,
                             User, UserRepository, UserPrincipal, RegistrationService,
                             AuthController, SecurityConfig, AdminSeeder,
                             Passkey, PasskeyService, PasskeyController and their helpers
accounts/                    AccountDirectory, AccountPostings (interfaces)
  internal/                  Account, AccountRepository, AccountService,
                             AccountNumberGenerator, AccountController
transactions/                TransactionPosted (event), TransactionType
  internal/                  Transaction, TransactionEntry, IdempotencyKey, repositories,
                             MoneyMovementService, PostingService, IdempotencyService,
                             TransactionQueryService, controllers
```

- `shared` is marked `@ApplicationModule(type = Type.OPEN)`.
- Controllers convert and validate input, then call one service method. They hold no business rules. `TransferController` calls `TransferVerifier` first.
- Entities never leave their module. Responses are records.

## 2. Shared types

```java
public record Money(BigDecimal amount, Currency currency) {

  public Money {
    // Throws ArithmeticException if there are more decimals than the currency allows
    amount = amount.setScale(currency.getDefaultFractionDigits(), RoundingMode.UNNECESSARY);
  }

  public Money plus(Money other) {
    requireSameCurrency(other);
    return new Money(amount.add(other.amount), currency);
  }

  public Money minus(Money other) {
    requireSameCurrency(other);
    return new Money(amount.subtract(other.amount), currency);
  }

  public boolean isLessThan(Money other) {
    requireSameCurrency(other);
    return amount.compareTo(other.amount) < 0;
  }

  private void requireSameCurrency(Money other) {
    if (!currency.equals(other.currency)) {
      throw new DomainException(ErrorCode.CURRENCY_MISMATCH);
    }
  }
}
```

The constructor always sets the same scale, so `equals` is safe on `Money`, even though it is not on a raw `BigDecimal`.

`CurrentUser(UUID userId, Role role, UUID customerId)` is the logged-in user. `customerId` is null for admins. Controllers receive it with `@AuthenticationPrincipal(expression = "currentUser")`, so reading the current user does not require a dependency on `identity`.

## 3. Customers and identity

**Registration** (`RegistrationService.register`, one transaction):

1. Trim the email and convert it to lower case.
2. Create the customer through `Customers`, then the user with a hashed password.
3. Flush. If a unique constraint on email fails, throw `EMAIL_TAKEN`.

Passwords must be at least 12 characters and at most 72 bytes, which is BCrypt's limit. Each hash is stored with its algorithm in front (`{bcrypt}…`), so the algorithm can change later.

**Security configuration:**

```java
@Bean
SecurityFilterChain api(HttpSecurity http) throws Exception {
  return http
      .authorizeHttpRequests(auth -> auth
          .requestMatchers(HttpMethod.POST, "/api/v1/auth/register").permitAll()
          .requestMatchers(HttpMethod.POST, "/api/v1/auth/passkeys/login",
              "/api/v1/auth/passkeys/login/options").permitAll()
          .requestMatchers("/actuator/health").permitAll()
          .anyRequest().authenticated())
      .csrf(csrf -> csrf.spa())
      .formLogin(form -> form
          .loginProcessingUrl("/api/v1/auth/login")
          .usernameParameter("email")
          .successHandler((req, res, auth) -> res.setStatus(204))
          .failureHandler((req, res, ex) -> problems.write(res, ErrorCode.BAD_CREDENTIALS))
          .permitAll())
      .logout(logout -> logout
          .logoutUrl("/api/v1/auth/logout")
          .logoutSuccessHandler((req, res, auth) -> res.setStatus(204)))
      .exceptionHandling(ex -> ex
          .authenticationEntryPoint((req, res, e) -> problems.write(res, ErrorCode.UNAUTHENTICATED))
          .accessDeniedHandler((req, res, e) -> problems.write(res, ErrorCode.FORBIDDEN)))
      .build();
}
```

- `problems` is a small helper in `shared` that writes a `ProblemDetail` as JSON.
- Login uses Spring's form login, so the body is `application/x-www-form-urlencoded` with `email` and `password`. In return, Spring handles the new session id and new CSRF token.
- Every `POST` and `PATCH`, including login and register, needs the `X-XSRF-TOKEN` header. The dashboard first calls `GET /auth/me`, which sets the `XSRF-TOKEN` cookie even when it returns 401.
- Role checks sit on controller methods, for example `@PreAuthorize("hasRole('ADMIN')")`, with `@EnableMethodSecurity` switched on.
- `AdminSeeder` creates an admin only if `moneyfollows.admin.email` and `moneyfollows.admin.password` are set. Set them only in the git-ignored `application-local.properties`.

**Password check for transfers:**

```java
public interface TransferVerifier {

  /** Throws REAUTHENTICATION_FAILED or VERIFICATION_LOCKED. Call it outside any transaction. */
  void verify(UUID userId, String password);
}
```

`PasswordTransferVerifier` does three things, each database write in its own short transaction:

1. **Count the attempt first**, with the query below. If it updates no row, transfers are locked: throw `VERIFICATION_LOCKED`.
2. **Compare the password** with the stored hash. If it is wrong, throw `REAUTHENTICATION_FAILED`.
3. **If it is right**, set `failed_verifications` to 0 and `verification_locked_until` to null.

```sql
UPDATE users
SET failed_verifications =
      CASE WHEN verification_locked_until IS NULL THEN failed_verifications + 1 ELSE 1 END,
    verification_locked_until =
      CASE WHEN verification_locked_until IS NULL AND failed_verifications + 1 >= 5
           THEN CAST(:now AS timestamptz) + INTERVAL '15 minutes' END
WHERE id = :userId
  AND (verification_locked_until IS NULL OR verification_locked_until <= :now)
```

Counting before comparing means parallel guesses cannot get past the limit of 5, even across instances. Never log the password.

**One user's checks also take turns**, with a lock in memory. Without it, five correct requests at the same moment would all be counted before the first could reset the count, and the user would be locked out. The lock is only for fairness: the limit itself is the database query. A request that waits more than 5 seconds for its turn gets `BUSY`.

**Passkeys for logging in and switching users:**

| Step | Call | What happens |
| --- | --- | --- |
| Enrol | `POST /auth/passkeys/options` with the password | `TransferVerifier` checks the password. The challenge is kept in the session |
| | `POST /auth/passkeys` with the device's answer | The public key is stored in `passkeys` |
| Log in or switch | `POST /auth/passkeys/login/options` | A new challenge, for any passkey of this site |
| | `POST /auth/passkeys/login` with the device's answer | The old session ends and a new one starts |

- Spring Security's `WebAuthnRelyingPartyOperations` does the cryptography. We call it from our own controller, so that the session holds the same `UserPrincipal` as after a password login.
- A challenge works once, whether the answer is right or wrong.
- User verification is required, so the device must check a biometric or its PIN.
- Enrolling needs the password. Otherwise a stolen session could add a passkey and keep its access.
- Switching invalidates the old session rather than renaming it, so nothing in it can reach the next user.
- A passkey logs in. It does not approve transfers, which still need the password (see [section 12](#12-later-passkeys-for-transfers)).
- `moneyfollows.passkeys.domain` and `moneyfollows.passkeys.origins` must match the address in the browser.

## 4. Accounts

**Interfaces for other modules:**

```java
public interface AccountDirectory {

  /** Throws ACCOUNT_NOT_FOUND unless the user is an admin or owns the account. */
  void requireReadable(UUID accountId, CurrentUser user);

  /** Throws ACCOUNT_NOT_FOUND unless the customer owns the account. */
  void requireOwned(UUID accountId, UUID customerId);

  /** Throws ACCOUNT_NOT_FOUND if there is no such number. */
  UUID idOf(String accountNumber);

  Map<UUID, String> numbersOf(Collection<UUID> accountIds);

  Set<UUID> ownedAmong(Collection<UUID> accountIds, UUID customerId);
}
```

```java
/** For PostingService only. Every method needs a transaction that is already open. */
public interface AccountPostings {

  void lock(Collection<UUID> accountIds);

  /** Returns the new balance. */
  Money debit(UUID accountId, Money amount);

  /** Returns the new balance. */
  Money credit(UUID accountId, Money amount);
}
```

`AccountDirectory` reads single columns, never `Account` entities. That way nothing puts an unlocked, possibly stale `Account` into the persistence context before `lock` runs.

**The entity owns the rules:**

```java
Money debit(Money amount) {
  requireActive();
  if (balance().isLessThan(amount)) {
    throw new DomainException(ErrorCode.INSUFFICIENT_FUNDS);
  }
  balance = balance().minus(amount).amount();
  return balance();
}

Money credit(Money amount) {
  requireActive();
  balance = balance().plus(amount).amount();
  return balance();
}
```

**Locking:**

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("select a from Account a where a.id in :ids order by a.id")
List<Account> lockAll(Collection<UUID> ids);
```

If it returns fewer accounts than requested, throw `ACCOUNT_NOT_FOUND`. In the SQL log, Hibernate writes this lock as `FOR NO KEY UPDATE`. It blocks other balance changes just like `FOR UPDATE`.

**Status changes** take the same lock, so an account cannot be closed in the middle of a transfer. The allowed changes are in the [state diagram](UML.md#7-account-status).

**Account numbers** have 12 digits: 11 from `account_number_seq`, then a Luhn check digit. The sequence prevents duplicates. The check digit catches every single-digit typo before money goes to the wrong account.

## 5. Moving money

For a transfer, `TransferController` first calls `TransferVerifier`, with no transaction open. After that, three services each have one job:

| Service | Transaction | Job |
| --- | --- | --- |
| `MoneyMovementService` | Opens it | Runs deposit, withdraw and transfer from start to finish |
| `IdempotencyService` | Joins (`MANDATORY`) | Claims, compares and completes keys |
| `PostingService` | Joins (`MANDATORY`) | The only code that changes balances |

`MANDATORY` makes a call fail if no transaction is open, rather than quietly running in its own.

```java
@Transactional
public MovementResult transfer(TransferCommand cmd, CurrentUser user, String key) {
  Optional<UUID> earlier = idempotency.claim(user.userId(), key, Operation.TRANSFER, cmd.hash());
  if (earlier.isPresent()) {
    return MovementResult.replayed(earlier.get());
  }

  directory.requireOwned(cmd.fromAccountId(), user.customerId());
  UUID toAccountId = directory.idOf(cmd.toAccountNumber());
  if (toAccountId.equals(cmd.fromAccountId())) {
    throw new DomainException(ErrorCode.SAME_ACCOUNT);
  }

  UUID transactionId = posting.post(new PostingCommand(
      TransactionType.TRANSFER, cmd.amount(), cmd.description(), user.userId(),
      List.of(PostingLine.debit(cmd.fromAccountId()), PostingLine.credit(toAccountId))));

  idempotency.complete(user.userId(), key, transactionId);
  return MovementResult.created(transactionId);
}
```

```java
@Transactional(propagation = Propagation.MANDATORY)
public UUID post(PostingCommand cmd) {
  accounts.lock(cmd.accountIds());

  Transaction transaction = Transaction.of(cmd, clock.instant());
  for (PostingLine line : cmd.lines()) {
    Money balanceAfter = switch (line.direction()) {
      case DEBIT -> accounts.debit(line.accountId(), cmd.amount());
      case CREDIT -> accounts.credit(line.accountId(), cmd.amount());
    };
    transaction.addEntry(line, cmd.amount(), balanceAfter);
  }

  transactions.save(transaction);
  events.publishEvent(new TransactionPosted(transaction.getId(), cmd.type(), cmd.amount()));
  return transaction.getId();
}
```

Ownership is checked before locking. This is safe because an account's owner never changes. Status and balance can change, so they are checked after locking.

**Claiming a key** is a native query:

```sql
INSERT INTO idempotency_keys (user_id, idempotency_key, operation, request_hash, created_at)
VALUES (:userId, :key, :operation, :hash, :now)
ON CONFLICT (user_id, idempotency_key) DO NOTHING
```

| Rows inserted | Meaning | Action |
| --- | --- | --- |
| 1 | New request | Continue |
| 0, same operation and hash | A repeat | Return the original transaction |
| 0, anything else | Key reused for a different request | Throw `IDEMPOTENCY_KEY_REUSED` |

- **Hash:** SHA-256 of the operation, account ids or number, amount at two decimals and description, joined with newlines. `100` and `100.00` therefore match.
- **The password** is not part of the hash and is never stored. A retry must send it again.
- **Completing a key:** use `@Modifying(flushAutomatically = true)`. The transaction row must reach the database before the key can point to it.
- **Failures** roll back the key as well, so the client can fix the cause and retry with the same key.
- **Lock waits** stop after 5 seconds. This covers both the row locks and a repeat waiting for the first request.

## 6. History

```sql
SELECT e.id, e.transaction_id, t.type, e.direction, e.amount, t.currency,
       e.balance_after, t.description, e.created_at
FROM transaction_entries e
JOIN transactions t ON t.id = e.transaction_id
WHERE e.account_id = :accountId
  AND e.id < :cursor           -- only when a cursor is given
  AND t.type = :type           -- only when filtered
  AND e.created_at >= :from    -- only when filtered
  AND e.created_at < :to       -- only when filtered
ORDER BY e.id DESC
LIMIT :limit + 1
```

- The extra row shows whether another page exists. Drop it from the response.
- `nextCursor` is the last returned `id`, Base64-encoded so clients treat it as opaque. It is null on the last page.
- `limit` defaults to 20 and is capped at 100.
- Add conditions with a `Specification`. Writing `:type IS NULL OR …` tends to fail on Postgres, which cannot infer the type of a null parameter.

## 7. API

All paths start with `/api/v1`. Amounts are strings. Times are ISO-8601 in UTC.

| Endpoint | Request | Success |
| --- | --- | --- |
| `POST /auth/register` | `fullName`, `email`, `password` | 201 |
| `POST /auth/login` | form: `email`, `password` | 204 |
| `POST /auth/logout` | none | 204 |
| `GET /auth/me` | none | 200 `email`, `role`, `fullName` |
| `POST /auth/passkeys/options` | `password` | 200 WebAuthn creation options |
| `POST /auth/passkeys` | WebAuthn registration response | 201 |
| `POST /auth/passkeys/login/options` | none | 200 WebAuthn request options |
| `POST /auth/passkeys/login` | WebAuthn authentication response | 204 |
| `POST /accounts` | `type` | 201 account |
| `GET /accounts` | admin only: `accountNumber` filter | 200 list |
| `GET /accounts/{id}` | none | 200 account |
| `PATCH /accounts/{id}/status` | `status` | 200 account |
| `POST /accounts/{id}/deposits` | `amount`, `description` | 201 transaction |
| `POST /accounts/{id}/withdrawals` | `amount`, `description` | 201 transaction |
| `POST /transfers` | `fromAccountId`, `toAccountNumber`, `amount`, `description`, `password` | 201 transaction |
| `GET /accounts/{id}/transactions` | `type`, `from`, `to`, `cursor`, `limit` | 200 `items`, `nextCursor` |
| `GET /transactions/{id}` | none | 200 transaction |

Customers see only their own accounts. Admins must pass `accountNumber` to `GET /accounts`; there is no list of everyone's accounts.

**Validation**

| Field | Rule |
| --- | --- |
| `amount` | Matches `^\d{1,12}(\.\d{1,2})?$` and is above zero |
| `toAccountNumber` | 12 digits with a valid check digit |
| `description` | Optional, up to 140 characters |
| `Idempotency-Key` header | 8 to 64 letters, digits or hyphens |

**History response:** each item has `transactionId`, `type`, `direction`, `amount`, `currency`, `balanceAfter`, `description` and `createdAt`. `from` is included and `to` is not.

**Transaction response**, as seen by the sender:

```json
{
  "id": "0199f3a2-7c1e-7b60-9f0e-3f2a5d1c8e44",
  "type": "TRANSFER",
  "amount": "12500.50",
  "currency": "INR",
  "description": "Rent",
  "createdAt": "2026-12-27T09:30:00Z",
  "entries": [
    { "accountNumber": "100000000016", "direction": "DEBIT", "balanceAfter": "37499.50" },
    { "accountNumber": "XXXXXXXX0024", "direction": "CREDIT", "balanceAfter": null }
  ]
}
```

The other person's account number is masked and their balance is null. Admins, and customers who own both accounts, see everything.

A repeated request returns the same status and body, plus the header `Idempotency-Replayed: true`.

## 8. Errors

Services throw `DomainException(ErrorCode)`. `ApiExceptionHandler` turns it into a `ProblemDetail` with a `code` field.

| Status | Codes |
| --- | --- |
| 400 | `VALIDATION_FAILED`, `IDEMPOTENCY_KEY_REQUIRED` |
| 401 | `UNAUTHENTICATED`, `BAD_CREDENTIALS`, `PASSKEY_REJECTED` |
| 403 | `FORBIDDEN` (wrong role, or bad CSRF token), `REAUTHENTICATION_FAILED` |
| 404 | `ACCOUNT_NOT_FOUND`, `TRANSACTION_NOT_FOUND` |
| 409 | `EMAIL_TAKEN`, `ACCOUNT_NOT_ACTIVE`, `ACCOUNT_NOT_EMPTY`, `INVALID_STATUS_CHANGE` |
| 422 | `INSUFFICIENT_FUNDS`, `CURRENCY_MISMATCH`, `SAME_ACCOUNT`, `IDEMPOTENCY_KEY_REUSED` |
| 429 | `VERIFICATION_LOCKED`, with `Retry-After` in seconds |
| 503 | `BUSY`, with `Retry-After: 1` |

- Map `PessimisticLockingFailureException` to `BUSY`.
- Let `AccessDeniedException` and `AuthenticationException` pass through the handler. A catch-all for `Exception` would otherwise turn a 403 into a 500.
- Every response has an `X-Request-Id` header, and every log line of that request carries the same id.
- Unexpected errors return 500 with a generic message. The details go to the log only.

## 9. Configuration

```properties
spring.jpa.hibernate.ddl-auto=validate
spring.jpa.open-in-view=false
spring.datasource.hikari.connection-init-sql=SET lock_timeout = '5s'
spring.mvc.problemdetails.enabled=true
server.servlet.session.timeout=15m
server.servlet.session.cookie.http-only=true
server.servlet.session.cookie.secure=true
server.servlet.session.cookie.same-site=lax
moneyfollows.passkeys.domain=localhost
moneyfollows.passkeys.origins=http://localhost:5173
```

The only currency is `Money.INR`. A second one needs a code change: a way to choose it when opening an account, and amounts that say which currency they are in.

If your browser rejects `Secure` cookies on `http://localhost`, set `server.servlet.session.cookie.secure=false` in `application-local.properties`.

## 10. Dashboard

The code lives in the `MoneyFollowsUI` repo. This section covers only what it needs from the API.

| Screen | Calls |
| --- | --- |
| Login, register | `/auth/*` |
| Accounts | `GET /accounts`, `POST /accounts` |
| Account details | `GET /accounts/{id}`, `GET /accounts/{id}/transactions` |
| Transfer: form, confirm, receipt | `POST /transfers` |
| Admin | `GET /accounts?accountNumber=`, deposits, withdrawals, status, history |
| Passkey setup, user menu | `/auth/passkeys/*` |

- Create one idempotency key per request. Keep it for every retry, and make a new one if the user changes anything. Going back and changing nothing is still the same request.
- Ask for the password on the confirm step. Keep it in memory only, and clear it once the backend answers.
- Remember on the device who enrolled a passkey, by name only.
- When the user changes, drop everything on screen.
- After a network error, say the result is unknown and offer a retry. Do not say the transfer failed.
- Format amounts with `Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' })`, for display only.

## 11. Tests

| Class | Covers |
| --- | --- |
| `MoneyTest` | Scale, arithmetic, currency mismatch |
| `AccountTest` | Debit and credit rules, status changes |
| `AccountNumberGeneratorTest` | Length, check digit |
| `PasskeyIT` | Enrolling, switching users, used and foreign challenges, wrong origin |
| `CashIT`, `TransferIT` | Each operation over HTTP: results, rules, validation, masking |
| `ModularityTest` | Module boundaries, no cycles, only `PostingService` uses `AccountPostings` |
| `SecurityIT` | 401, 403, CSRF, new session id on login |
| `OwnershipIT` | 404 for other customers' accounts and transactions |
| `IdempotencyIT` | Replay, reused key, retry after failure, parallel repeats |
| `TransferVerifierIT` | Wrong password, lockout and expiry, reset on success, parallel guesses, parallel correct transfers |
| `PasswordTransferVerifierIT` | The guess limit holds across instances |
| `ConcurrencyIT` | Parallel transfers, withdrawals, repeats and opposite transfers, 20 runs each. Calls the service directly, because the password check would spread requests out |
| `LedgerInvariantIT` | Random operations, then the balance query from the [ERD](ERD.md#3-rules-the-database-enforces) |
| `HistoryIT` | Filters, and paging while new entries arrive |

`*IT` classes run against `postgres:18` in Testcontainers. Add the Maven Failsafe plugin, or `./mvnw verify` will skip them.

## 12. Later: passkeys for transfers

Not part of Stage 1, where passkeys only log in and switch users. Customers will approve transfers with the biometrics built into their device, and use the password if that fails.

One browser standard, WebAuthn (passkeys), covers every platform, so there is no separate integration for each:

| Device | What the customer uses |
| --- | --- |
| Mac | Touch ID |
| iPhone, iPad | Face ID or Touch ID |
| Windows laptop | Windows Hello: fingerprint, face or PIN |
| Android phone | Fingerprint, face or screen lock |

- **Biometrics never leave the device.** The backend stores a public key and checks a signature.
- **Each transfer gets its own challenge.** The backend creates it, ties it to that exact transfer (accounts and amount), and accepts it once within 5 minutes.
- **Require user verification,** so the device must check a biometric or its own PIN.
- **Adding a passkey needs the password,** and a customer can add several devices.
- **What changes:** an endpoint for the challenge of one transfer, and a wider `TransferVerifier` that accepts a password or a passkey response. `MoneyMovementService` and `PostingService` stay the same.
- **Domain:** passkeys are tied to the site's domain. Settle the production domain before customers enrol.

**The fallback sets the security level.** If the password always works, someone who steals it can skip the passkey. Keep the same lockout on the password, and consider a lower transfer limit when it is used.
