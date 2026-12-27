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
