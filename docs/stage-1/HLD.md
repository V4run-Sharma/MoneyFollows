# Stage 1: High-Level Design

What the system is made of and why. Related: [LLD](LLD.md) · [ERD](ERD.md) · [UML](UML.md)

## 1. Purpose

A small core banking system. Customers hold rupee accounts and move money between them. The balance must stay correct when requests are retried, repeated or run at the same time.

| In scope | Out of scope |
| --- | --- |
| Registration, login with a password or passkey, two roles | Payments, gateways, webhooks, Kafka (Stage 2) |
| Accounts and their status | Full double-entry, reconciliation, audit log (Stage 3) |
| Deposits, withdrawals, transfers | Other currencies, interest, fees |
| Transaction history | Cards, KYC |
| Web dashboard | Password reset, email verification |

## 2. System context

```mermaid
flowchart LR
  customer(["Customer"])
  admin(["Admin<br/>(acts as bank teller)"])
  system["MoneyFollows<br/>accounts, transfers, history"]

  customer -->|"opens accounts, transfers money, views history"| system
  admin -->|"deposits, withdraws, freezes and closes accounts"| system
```

There are no external systems in Stage 1. Payment gateways arrive in Stage 2.

## 3. Containers

```mermaid
flowchart TB
  user(["Customer or admin"])
  subgraph client["Browser, MoneyFollowsUI repo"]
    spa["Dashboard<br/>React, TypeScript, Vite"]
  end
  subgraph server["Backend, MoneyFollows repo"]
    api["MoneyFollows application<br/>Java 25, Spring Boot 4.2"]
  end
  db[("PostgreSQL 18")]

  user --> spa
  spa -->|"JSON over HTTPS, /api/v1<br/>session cookie and CSRF token"| api
  api -->|"JDBC"| db
```

The dashboard and the backend live in separate repos and are built and released separately. The browser must still see both at one address (origin), so that session cookies work without CORS:

- **Development:** Vite proxies `/api` to port 8080.
- **Production:** a reverse proxy serves the dashboard files and forwards `/api` to the backend.

The API section of the [LLD](LLD.md#7-api) is the contract between the two. Because they are released separately, API changes must keep the current dashboard working.

## 4. Modules

```mermaid
flowchart TB
  identity["identity<br/>users, login, roles, passkeys"]
  transactions["transactions<br/>posting, history, idempotency"]
  customers["customers<br/>customer profile"]
  accounts["accounts<br/>accounts, status, balance"]
  shared["shared<br/>Money, CurrentUser, errors"]

  identity --> customers
  transactions --> accounts
  transactions --> identity
  identity --> shared
  customers --> shared
  accounts --> shared
  transactions --> shared
```

| Module | Owns tables | Offers other modules |
| --- | --- | --- |
| `customers` | `customers` | Create and read a customer |
| `identity` | `users`, `passkeys` | The password check for transfers; it also puts a `CurrentUser` on each request |
| `accounts` | `accounts` | Ownership checks; lock, credit and debit |
| `transactions` | `transactions`, `transaction_entries`, `idempotency_keys` | The `TransactionPosted` event |
| `shared` | none | Common types |

Rules, checked by a Spring Modulith test:

- A module uses another only through its public interfaces, and only along the arrows above.
- A module never reads another module's tables. Foreign keys cross modules, but Java code refers to other modules' rows by id only.
- Only `PostingService` changes a balance.

## 5. Moving money

```mermaid
flowchart LR
  request["Request with<br/>Idempotency-Key"] --> verify["Check password<br/>(transfers only)"]
  verify --> claim["Claim key"]
  claim --> lock["Lock accounts<br/>in id order"]
  lock --> check["Check status<br/>and funds"]
  check --> write["Write balances,<br/>transaction, entries"]
  write --> commit["Commit"]
  claim -.->|"key already used"| replay["Return the<br/>original result"]
```

Everything from claim to commit is one database transaction, so a transfer happens completely or not at all. The step-by-step design is in the [LLD](LLD.md#5-moving-money).

## 6. Key decisions

| Decision | Reason | What we give up |
| --- | --- | --- |
| Modular monolith | A transfer fits in one local transaction | Modules cannot be deployed or scaled separately |
| Pessimistic row locks | Predictable when one account is busy; no retry loops | Transfers on the same account run one at a time |
| Stored balance plus entries | Fast reads, and entries can prove the balance | Two places must agree, so a test checks they do |
| Idempotency keys in Postgres | The key and the money commit together | Extra rows that will need cleaning up one day |
| Server-side session | Easy to revoke; the session id is hidden from JavaScript | The server holds state (see section 8) |
| Password again for every transfer | A stolen session cannot move money; needs no new service | Does not help if the password itself is stolen; approving with a passkey comes later |
| Passkeys to switch users on one device | Fast, and nobody types a password in front of others | Names of enrolled people are visible on that device |
| Only admins deposit and withdraw | Customers cannot create money | Demos need an admin login |

## 7. Quality goals

| Goal | How it is met |
| --- | --- |
| **Correctness** | One transaction per movement, row locks, database constraints as a backstop |
| **Safe retries** | Every money request needs an `Idempotency-Key` |
| **Traceability** | Transactions and entries are never edited; each records who started it |
| **Security** | Hashed passwords, `HttpOnly` cookie, CSRF tokens, ownership checks in services, 404 for other people's data |
| **Fast failure** | Lock waits stop after 5 seconds and return 503; retrying with the same key is safe |
| **Observability** | Health endpoint, plus structured logs with a request id. Never log passwords or session ids |

## 8. Deployment

A reverse proxy, the dashboard as static files, one backend instance and one Postgres database. Flyway applies migrations at startup.

Sessions live in memory, so a restart logs everyone out. To run a second instance, first move sessions to Postgres with Spring Session JDBC. The locks and idempotency keys already work across instances because they live in the database.

## 9. Known gaps

Accepted for Stage 1. Fix the first two before any public deployment.

- No limit on login attempts. Transfers do have one.
- No email verification, so anyone can register any address.
- A passkey cannot be listed or removed yet. After losing a device, its passkey still works for whoever can unlock it.
- Someone logged in can tell whether an account number exists by trying a transfer. The owner is never shown.
- Deposits and withdrawals have no matching cash account until Stage 3.

## 10. How later stages fit

| Stage | What is added | What stays the same |
| --- | --- | --- |
| 2: Payments | A `payments` module; an outbox and Kafka fed by `TransactionPosted` | Accounts, transfers, API |
| 3: Ledger | Double-entry journal inside `PostingService`; a `reconciliation` module | Callers of `PostingService`, API |
