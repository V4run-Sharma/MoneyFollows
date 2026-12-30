package io.github.v4runsharma.transactions.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.jspecify.annotations.Nullable;

/** Tells a repeated request from a different one that reuses its key. */
final class RequestHash {

  private RequestHash() {}

  /** Only the description can contain a line break, and it comes last, so parts cannot mix. */
  static String of(Operation operation, String from, String to, String amount,
      @Nullable String description) {
    String text = String.join("\n", operation.name(), from, to, amount,
        description == null ? "" : description);
    try {
      byte[] hash = MessageDigest.getInstance("SHA-256")
          .digest(text.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("Every Java platform has SHA-256", ex);
    }
  }

}
