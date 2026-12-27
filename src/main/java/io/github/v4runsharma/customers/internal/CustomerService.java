package io.github.v4runsharma.customers.internal;

import io.github.v4runsharma.customers.CustomerView;
import io.github.v4runsharma.customers.Customers;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CustomerService implements Customers {

  private final CustomerRepository customers;
  private final Clock clock;

  CustomerService(CustomerRepository customers, Clock clock) {
    this.customers = customers;
    this.clock = clock;
  }

  @Override
  @Transactional
  public UUID create(String fullName, String email) {
    return customers.save(new Customer(fullName, email, clock.instant())).id();
  }

  @Override
  @Transactional(readOnly = true)
  public CustomerView get(UUID customerId) {
    Customer customer = customers.findById(customerId).orElseThrow();
    return new CustomerView(customer.id(), customer.fullName(), customer.email());
  }

}
