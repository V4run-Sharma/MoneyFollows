package io.github.v4runsharma.identity.internal;

import java.nio.ByteBuffer;
import java.util.UUID;
import org.springframework.security.web.webauthn.api.Bytes;

/** A passkey stores a user handle to say whose it is. Ours is the 16 bytes of the user id. */
final class UserHandles {

  private UserHandles() {}

  static Bytes of(UUID userId) {
    return new Bytes(ByteBuffer.allocate(16)
        .putLong(userId.getMostSignificantBits())
        .putLong(userId.getLeastSignificantBits())
        .array());
  }

  static UUID toUserId(Bytes handle) {
    ByteBuffer bytes = ByteBuffer.wrap(handle.getBytes());
    return new UUID(bytes.getLong(), bytes.getLong());
  }

}
