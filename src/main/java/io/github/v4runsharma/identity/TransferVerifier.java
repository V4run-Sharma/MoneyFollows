package io.github.v4runsharma.identity;

import java.util.UUID;

/** Confirms that the person at the keyboard is the user, not someone with a stolen session. */
public interface TransferVerifier {

  /** Throws REAUTHENTICATION_FAILED or VERIFICATION_LOCKED. Call it outside any transaction. */
  void verify(UUID userId, String password);

}
