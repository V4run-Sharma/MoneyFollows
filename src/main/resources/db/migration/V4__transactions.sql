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
