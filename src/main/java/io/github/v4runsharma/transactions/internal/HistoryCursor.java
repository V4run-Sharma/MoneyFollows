package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** The last entry id of a page, encoded so that clients treat it as opaque. */
final class HistoryCursor {

  private HistoryCursor() {}

  static String encode(long entryId) {
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(Long.toString(entryId).getBytes(StandardCharsets.UTF_8));
  }

  static long decode(String cursor) {
    try {
      return Long.parseLong(
          new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8));
    } catch (IllegalArgumentException ex) {
      throw new DomainException(ErrorCode.VALIDATION_FAILED);
    }
  }

}
