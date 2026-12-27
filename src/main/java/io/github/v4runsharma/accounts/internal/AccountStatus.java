package io.github.v4runsharma.accounts.internal;

enum AccountStatus {
  ACTIVE,
  FROZEN,
  CLOSED;

  /** A frozen account must be unfrozen before it can be closed. Closing is permanent. */
  boolean canBecome(AccountStatus next) {
    return switch (this) {
      case ACTIVE -> next == FROZEN || next == CLOSED;
      case FROZEN -> next == ACTIVE;
      case CLOSED -> false;
    };
  }
}
