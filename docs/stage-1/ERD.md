# Stage 1: Entity Relationship Diagram

Tables, relationships and the SQL to create them. Related: [HLD](HLD.md) · [LLD](LLD.md) · [UML](UML.md)

## 1. Diagram

```mermaid
erDiagram
  customers |o--o| users : "logs in as"
  customers ||--o{ accounts : "owns"
  users ||--o{ transactions : "starts"
  users ||--o{ idempotency_keys : "sends"
  users ||--o{ passkeys : "logs in with"
  transactions ||--|{ transaction_entries : "is made of"
  accounts ||--o{ transaction_entries : "is changed by"
  transactions |o--o| idempotency_keys : "is the result of"

  customers {
    uuid id PK
    varchar full_name
    varchar email UK
    timestamptz created_at
  }
  users {
    uuid id PK
    varchar email UK
    varchar password_hash
    varchar role "CUSTOMER or ADMIN"
    uuid customer_id FK, UK "null for admins"
    integer failed_verifications
    timestamptz verification_locked_until "null when not locked"
    timestamptz created_at
  }
  accounts {
    uuid id PK
    uuid customer_id FK
    varchar account_number UK "12 digits"
    varchar type "CHECKING or SAVINGS"
    varchar currency "INR"
    numeric balance "never negative"
    varchar status "ACTIVE, FROZEN or CLOSED"
    bigint version
    timestamptz created_at
  }
  transactions {
    uuid id PK
    varchar type "DEPOSIT, WITHDRAWAL or TRANSFER"
    numeric amount "above zero"
    varchar currency
    varchar description "optional"
    uuid initiated_by FK
    timestamptz created_at
  }
  transaction_entries {
    bigint id PK
    uuid transaction_id FK
    uuid account_id FK
    varchar direction "DEBIT or CREDIT"
    numeric amount "above zero"
    numeric balance_after
    timestamptz created_at
  }
  idempotency_keys {
    uuid user_id PK, FK
    varchar idempotency_key PK
    varchar operation
    varchar request_hash "SHA-256"
    uuid transaction_id FK, UK "set before commit"
    timestamptz created_at
  }
  passkeys {
    uuid id PK
    uuid user_id FK
    bytea credential_id UK
    bytea public_key
    bytea attestation_object
    bigint signature_count
    varchar transports
    boolean backup_eligible
    boolean backed_up
    timestamptz created_at
    timestamptz last_used_at
  }
```

`event_publication` also exists. It belongs to Spring Modulith and has no links to these tables.

## 2. Relationships

| From | To | Meaning |
| --- | --- | --- |
| customer | user | A customer has one login. An admin user has no customer. |
| customer | accounts | A customer can own many accounts. An account has one owner, who never changes. |
| transaction | entries | One entry for a deposit or withdrawal, two for a transfer. |
| account | entries | An account's history is its list of entries. |
| user + key | transaction | One key produces at most one transaction. |
| user | passkeys | One for each device, or for each account that syncs them. |

## 3. Rules the database enforces

| Rule | How |
| --- | --- |
| A balance never goes below zero | `CHECK (balance >= 0)` |
| Amounts are positive | `CHECK (amount > 0)` |
| Customers have a profile, admins do not | `CHECK` on `role` and `customer_id` |
| A transaction touches an account once | `UNIQUE (transaction_id, account_id)` |
| A key is used once per user | Primary key `(user_id, idempotency_key)` |

**Enforced by code and tests, not by the database:**

- Credits minus debits equals `accounts.balance`, for every account.
- A transfer has exactly one debit and one credit, for the same amount.
- `transactions` and `transaction_entries` rows are never updated or deleted.

This query checks the first rule. It must return no rows:

```sql
SELECT a.id, a.balance, COALESCE(e.total, 0) AS entries_total
FROM accounts a
LEFT JOIN (
  SELECT account_id,
         SUM(CASE direction WHEN 'CREDIT' THEN amount ELSE -amount END) AS total
  FROM transaction_entries
  GROUP BY account_id
) e ON e.account_id = a.id
WHERE a.balance <> COALESCE(e.total, 0);
```

## 4. Migrations

Files go in `src/main/resources/db/migration`.

**`V1__event_publication.sql`**

```sql
CREATE TABLE event_publication (
  id                     UUID PRIMARY KEY,
  listener_id            VARCHAR(255) NOT NULL,
  event_type             VARCHAR(255) NOT NULL,
  serialized_event       TEXT         NOT NULL,
  publication_date       TIMESTAMPTZ  NOT NULL,
  completion_date        TIMESTAMPTZ,
  status                 VARCHAR(255),
  completion_attempts    INTEGER      NOT NULL,
  last_resubmission_date TIMESTAMPTZ
);
```

**`V2__customers_and_users.sql`**

```sql
CREATE TABLE customers (
  id         UUID PRIMARY KEY,
  full_name  VARCHAR(120) NOT NULL,
  email      VARCHAR(254) NOT NULL UNIQUE CHECK (email = lower(email)),
  created_at TIMESTAMPTZ  NOT NULL
);

CREATE TABLE users (
  id            UUID PRIMARY KEY,
  email         VARCHAR(254) NOT NULL UNIQUE CHECK (email = lower(email)),
  password_hash VARCHAR(255) NOT NULL,
  role          VARCHAR(20)  NOT NULL CHECK (role IN ('CUSTOMER', 'ADMIN')),
  customer_id   UUID UNIQUE REFERENCES customers (id),
  failed_verifications      INTEGER NOT NULL DEFAULT 0,
  verification_locked_until TIMESTAMPTZ,
  created_at    TIMESTAMPTZ  NOT NULL,
  CONSTRAINT users_customer_matches_role
    CHECK ((role = 'CUSTOMER') = (customer_id IS NOT NULL))
);
```

**`V3__accounts.sql`**

```sql
CREATE SEQUENCE account_number_seq START WITH 10000000001 MAXVALUE 99999999999;

CREATE TABLE accounts (
  id             UUID PRIMARY KEY,
  customer_id    UUID          NOT NULL REFERENCES customers (id),
  account_number VARCHAR(12)   NOT NULL UNIQUE CHECK (account_number ~ '^[0-9]{12}$'),
  type           VARCHAR(20)   NOT NULL CHECK (type IN ('CHECKING', 'SAVINGS')),
  currency       VARCHAR(3)    NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
  balance        NUMERIC(19,4) NOT NULL DEFAULT 0 CHECK (balance >= 0),
  status         VARCHAR(20)   NOT NULL CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED')),
  version        BIGINT        NOT NULL DEFAULT 0,
  created_at     TIMESTAMPTZ   NOT NULL
);

CREATE INDEX accounts_customer_id_idx ON accounts (customer_id);
```

**`V4__transactions.sql`**

```sql
CREATE TABLE transactions (
  id           UUID PRIMARY KEY,
  type         VARCHAR(20)   NOT NULL CHECK (type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER')),
  amount       NUMERIC(19,4) NOT NULL CHECK (amount > 0),
  currency     VARCHAR(3)    NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
  description  VARCHAR(140),
  initiated_by UUID          NOT NULL REFERENCES users (id),
  created_at   TIMESTAMPTZ   NOT NULL
);

CREATE TABLE transaction_entries (
  id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  transaction_id UUID          NOT NULL REFERENCES transactions (id),
  account_id     UUID          NOT NULL REFERENCES accounts (id),
  direction      VARCHAR(6)    NOT NULL CHECK (direction IN ('DEBIT', 'CREDIT')),
  amount         NUMERIC(19,4) NOT NULL CHECK (amount > 0),
  balance_after  NUMERIC(19,4) NOT NULL CHECK (balance_after >= 0),
  created_at     TIMESTAMPTZ   NOT NULL,
  UNIQUE (transaction_id, account_id)
);

CREATE INDEX transaction_entries_history_idx ON transaction_entries (account_id, id DESC);

CREATE TABLE idempotency_keys (
  user_id         UUID        NOT NULL REFERENCES users (id),
  idempotency_key VARCHAR(64) NOT NULL,
  operation       VARCHAR(20) NOT NULL CHECK (operation IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER')),
  request_hash    VARCHAR(64) NOT NULL,
  transaction_id  UUID UNIQUE REFERENCES transactions (id),
  created_at      TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (user_id, idempotency_key)
);
```

**`V5__passkeys.sql`**

```sql
CREATE TABLE passkeys (
  id                 UUID PRIMARY KEY,
  user_id            UUID         NOT NULL REFERENCES users (id),
  credential_id      BYTEA        NOT NULL UNIQUE,
  public_key         BYTEA        NOT NULL,
  attestation_object BYTEA        NOT NULL,
  signature_count    BIGINT       NOT NULL,
  transports         VARCHAR(100) NOT NULL,
  backup_eligible    BOOLEAN      NOT NULL,
  backed_up          BOOLEAN      NOT NULL,
  created_at         TIMESTAMPTZ  NOT NULL,
  last_used_at       TIMESTAMPTZ
);

CREATE INDEX passkeys_user_id_idx ON passkeys (user_id);
```

## 5. Notes

- **Ids:** UUID version 7, created by Hibernate. They sort by time, which keeps indexes compact.
- **`transaction_entries.id` is a number** because history pages use it as a cursor. An entry is inserted while its account is locked, so within one account a later entry always has a higher id.
- **`version`** backs up the row locks. If code ever saves an account from a stale copy, Hibernate throws instead of overwriting the balance.
- **`passkeys` holds public keys only.** The private key and the biometrics never leave the device. Verifying a login needs `attestation_object`, and `signature_count` helps to detect a copied key.
- **`email` is stored twice** on purpose: `users.email` is for logging in, `customers.email` is for contact. They start out equal.
