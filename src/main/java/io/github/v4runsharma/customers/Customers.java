package io.github.v4runsharma.customers;

import java.util.UUID;

/** Customer profiles, for other modules. */
public interface Customers {

  /** The email must already be trimmed and lower case. */
  UUID create(String fullName, String email);

  /** @throws java.util.NoSuchElementException if there is no such customer */
  CustomerView get(UUID customerId);

}
