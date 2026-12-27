package io.github.v4runsharma.shared;

import java.io.Serializable;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The logged-in user. {@code customerId} is null for admins. */
public record CurrentUser(UUID userId, Role role, @Nullable UUID customerId)
    implements Serializable {}
