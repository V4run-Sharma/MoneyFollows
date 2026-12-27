package io.github.v4runsharma.identity.internal;

import io.github.v4runsharma.shared.Role;
import org.jspecify.annotations.Nullable;

/** {@code fullName} is null for admins, who have no customer profile. */
record MeResponse(String email, Role role, @Nullable String fullName) {}
