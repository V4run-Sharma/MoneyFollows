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
