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
