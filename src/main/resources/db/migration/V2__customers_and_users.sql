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
