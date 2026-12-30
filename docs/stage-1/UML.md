# Stage 1: UML Diagrams

Related: [HLD](HLD.md) · [LLD](LLD.md) · [ERD](ERD.md)

Mermaid has no use-case or activity diagram type, so sections 1 and 8 use flowcharts instead.

## 1. Use cases

```mermaid
flowchart LR
  customer(["Customer"])
  admin(["Admin"])

  subgraph moneyfollows["MoneyFollows"]
    register(["Register"])
    login(["Log in and out"])
    switch(["Switch user with a passkey"])
    open(["Open an account"])
    transfer(["Transfer money"])
    view(["View accounts and history"])
    deposit(["Deposit cash"])
    withdraw(["Withdraw cash"])
    status(["Freeze, unfreeze or close an account"])
  end

  customer --> register
  customer --> login
  customer --> switch
  customer --> open
  customer --> transfer
  customer --> view
  admin --> login
  admin --> view
  admin --> deposit
  admin --> withdraw
  admin --> status
```

## 2. Class diagram: domain

```mermaid
classDiagram
  direction LR

  class Money {
    <<record>>
    BigDecimal amount
    Currency currency
    plus(Money) Money
    minus(Money) Money
    isLessThan(Money) boolean
  }
  class Customer {
    UUID id
    String fullName
    String email
    Instant createdAt
  }
  class User {
    UUID id
    String email
    String passwordHash
    Role role
    UUID customerId
    int failedVerifications
    Instant verificationLockedUntil
  }
  class Account {
    UUID id
    UUID customerId
    String accountNumber
    AccountType type
    AccountStatus status
    String currency
    BigDecimal balance
    long version
    debit(Money) Money
    credit(Money) Money
    changeStatus(AccountStatus) void
  }
  class Transaction {
    UUID id
    TransactionType type
    BigDecimal amount
    String currency
    String description
    UUID initiatedBy
    Instant createdAt
    addEntry(PostingLine, Money, Money) void
  }
  class TransactionEntry {
    Long id
    UUID accountId
    Direction direction
    BigDecimal amount
    BigDecimal balanceAfter
  }
  class IdempotencyKey {
    UUID userId
    String key
    Operation operation
    String requestHash
    UUID transactionId
  }
  class Role {
    <<enumeration>>
    CUSTOMER
    ADMIN
  }
  class AccountStatus {
    <<enumeration>>
    ACTIVE
    FROZEN
    CLOSED
  }
  class AccountType {
    <<enumeration>>
    CHECKING
    SAVINGS
  }
  class TransactionType {
    <<enumeration>>
    DEPOSIT
    WITHDRAWAL
    TRANSFER
  }
  class Direction {
    <<enumeration>>
    DEBIT
    CREDIT
  }

  User --> Role
  User "0..1" ..> "0..1" Customer : by id
  Account "0..*" ..> "1" Customer : by id
  Account --> AccountStatus
  Account --> AccountType
  Account ..> Money : uses
  Transaction "1" *-- "1..2" TransactionEntry
  Transaction --> TransactionType
  TransactionEntry --> Direction
  TransactionEntry "0..*" ..> "1" Account : by id
  IdempotencyKey "0..1" ..> "1" Transaction : by id
```

A solid arrow is a Java reference. A dashed arrow marked "by id" is only a stored UUID, which keeps modules separate.

## 3. Class diagram: services

```mermaid
classDiagram
  direction TB

  class TransferController {
    <<controller>>
    create(TransferRequest, String, CurrentUser) ResponseEntity
  }
  class TransferVerifier {
    <<interface>>
    verify(UUID, String) void
  }
  class PasswordTransferVerifier {
    <<service>>
  }
  class MoneyMovementService {
    <<service>>
    deposit(CashCommand, CurrentUser, String) MovementResult
    withdraw(CashCommand, CurrentUser, String) MovementResult
    transfer(TransferCommand, CurrentUser, String) MovementResult
  }
  class IdempotencyService {
    <<service>>
    claim(UUID, String, Operation, String) Optional~UUID~
    complete(UUID, String, UUID) void
  }
  class PostingService {
    <<service>>
    post(PostingCommand) UUID
  }
  class TransactionQueryService {
    <<service>>
    get(UUID, CurrentUser) TransactionResponse
    history(HistoryQuery, CurrentUser) HistoryPage
  }
  class AccountDirectory {
    <<interface>>
    requireReadable(UUID, CurrentUser) void
    requireOwned(UUID, UUID) void
    idOf(String) UUID
    numbersOf(Collection~UUID~) Map
    ownedAmong(Collection~UUID~, UUID) Set
  }
  class AccountPostings {
    <<interface>>
    lock(Collection~UUID~) void
    debit(UUID, Money) Money
    credit(UUID, Money) Money
  }
  class AccountService {
    <<service>>
  }

  TransferController --> TransferVerifier
  TransferVerifier <|.. PasswordTransferVerifier
  TransferController --> MoneyMovementService
  TransferController --> TransactionQueryService
  MoneyMovementService --> IdempotencyService
  MoneyMovementService --> PostingService
  MoneyMovementService --> AccountDirectory
  TransactionQueryService --> AccountDirectory
  PostingService --> AccountPostings
  AccountDirectory <|.. AccountService
  AccountPostings <|.. AccountService
```

`AccountDirectory`, `AccountPostings` and `AccountService` belong to `accounts`. `TransferVerifier` and `PasswordTransferVerifier` belong to `identity`. The rest belong to `transactions`.

## 4. Sequence: transfer

```mermaid
sequenceDiagram
  autonumber
  actor C as Customer
  participant T as TransferController
  participant V as TransferVerifier
  participant M as MoneyMovementService
  participant I as IdempotencyService
  participant A as Accounts module
  participant P as PostingService
  participant D as PostgreSQL

  C->>T: POST /transfers with Idempotency-Key
  T->>T: Validate input
  T->>V: verify(user, password)
  V->>D: Count attempt, reset if correct
  V-->>T: Password correct
  T->>M: transfer(command, user, key)
  activate M
  M->>D: BEGIN
  M->>I: claim(key, hash)
  I->>D: INSERT key ON CONFLICT DO NOTHING
  D-->>I: 1 row
  I-->>M: New request
  M->>A: requireOwned(from), idOf(to number)
  A->>D: Read ids only
  M->>P: post(command)
  P->>A: lock(from, to)
  A->>D: SELECT accounts in id order FOR UPDATE
  P->>A: debit(from), credit(to)
  Note over A: Checks status, currency and funds
  P->>D: Insert transaction and 2 entries
  P-->>M: transactionId
  M->>I: complete(key, transactionId)
  I->>D: UPDATE key
  M->>D: COMMIT
  M-->>T: Created
  deactivate M
  T-->>C: 201 with transaction
```

If the password is wrong, nothing after step 5 runs. If a step inside the transaction fails, the whole transaction rolls back, including the claimed key.

## 5. Sequence: the same request twice at once

```mermaid
sequenceDiagram
  autonumber
  participant R1 as Request 1
  participant D as PostgreSQL
  participant R2 as Request 2, same key

  R1->>D: INSERT key
  D-->>R1: 1 row
  R2->>D: INSERT key ON CONFLICT DO NOTHING
  Note over R2,D: Waits for request 1

  alt Request 1 commits
    R1->>D: Move money, COMMIT
    D-->>R2: 0 rows
    R2->>D: Read key and original transaction
    Note over R2: Returns the same result, no money moves
  else Request 1 rolls back
    R1->>D: ROLLBACK
    D-->>R2: 1 row
    Note over R2: Runs as a new request
  else Request 1 takes over 5 seconds
    D-->>R2: Lock timeout
    Note over R2: Returns 503, safe to retry
  end
```

## 6. Sequence: login

```mermaid
sequenceDiagram
  autonumber
  participant B as Dashboard
  participant S as Spring Security
  participant U as UserRepository

  B->>S: GET /auth/me
  S-->>B: 401 and XSRF-TOKEN cookie
  B->>S: POST /auth/login with X-XSRF-TOKEN
  S->>U: Find user by email
  U-->>S: User or nothing
  S->>S: Check password hash
  alt Correct
    S->>S: Change session id, clear CSRF token
    S-->>B: 204 and session cookie
    B->>S: GET /auth/me
    S-->>B: 200 with user and new XSRF-TOKEN
  else Wrong email or password
    S-->>B: 401 BAD_CREDENTIALS
  end
```

Both failures return the same response, so it does not reveal which emails are registered.

**Switching users with a passkey:**

```mermaid
sequenceDiagram
  autonumber
  participant D as Device
  participant B as Dashboard
  participant P as PasskeyController
  participant S as PasskeyService

  Note over B: Asha is logged in
  B->>P: POST /auth/passkeys/login/options
  P-->>B: Challenge, kept in Asha's session
  B->>D: Sign the challenge
  D->>D: Check Ravi's fingerprint, face or PIN
  D-->>B: Signature from Ravi's passkey
  B->>P: POST /auth/passkeys/login
  P->>S: Verify challenge, origin and signature
  alt Accepted
    P->>P: End Asha's session, start a new one for Ravi
    P-->>B: 204 and a new session cookie
    B->>P: GET /auth/me
    P-->>B: 200 with Ravi and a new XSRF-TOKEN
  else Rejected
    P-->>B: 401 PASSKEY_REJECTED
    Note over B: Asha stays logged in. Ravi can use the password
  end
```

## 7. Account status

```mermaid
stateDiagram-v2
  [*] --> ACTIVE : open
  ACTIVE --> FROZEN : freeze
  FROZEN --> ACTIVE : unfreeze
  ACTIVE --> CLOSED : close, balance must be zero
  CLOSED --> [*]
```

Only an `ACTIVE` account can send or receive money. A frozen account must be unfrozen before it can be closed. Closing is permanent.

## 8. Activity: handling a money request

```mermaid
flowchart TD
  start(["Money request"]) --> valid{"Input valid?"}
  valid -->|no| e400["400"]
  valid -->|yes| password{"Password correct?<br/>(transfers only)"}
  password -->|no| e403["403, or 429 if locked"]
  password -->|yes| claim{"Key is new?"}
  claim -->|no| same{"Same request?"}
  same -->|yes| replay["Return original result"]
  same -->|no| e422a["422 IDEMPOTENCY_KEY_REUSED"]
  claim -->|yes| found{"Accounts found<br/>and allowed?"}
  found -->|no| e404["404"]
  found -->|yes| lock["Lock accounts in id order"]
  lock --> active{"All ACTIVE?"}
  active -->|no| e409["409 ACCOUNT_NOT_ACTIVE"]
  active -->|yes| funds{"Enough funds?"}
  funds -->|no| e422b["422 INSUFFICIENT_FUNDS"]
  funds -->|yes| write["Write balances, transaction,<br/>entries and key"]
  write --> commit(["Commit, return 201"])
```

Login and role checks happen before this. Every error after the key is claimed rolls everything back.
