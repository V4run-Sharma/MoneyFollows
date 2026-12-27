package io.github.v4runsharma.customers.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "customers")
class Customer {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  private String fullName;
  private String email;
  private Instant createdAt;

  protected Customer() {}

  Customer(String fullName, String email, Instant createdAt) {
    this.fullName = fullName;
    this.email = email;
    this.createdAt = createdAt;
  }

  UUID id() {
    return id;
  }

  String fullName() {
    return fullName;
  }

  String email() {
    return email;
  }

}
