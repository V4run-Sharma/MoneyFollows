package io.github.v4runsharma.customers;

import java.util.UUID;

public record CustomerView(UUID id, String fullName, String email) {}
