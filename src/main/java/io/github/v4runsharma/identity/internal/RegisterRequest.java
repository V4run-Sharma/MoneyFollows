package io.github.v4runsharma.identity.internal;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;

record RegisterRequest(
    @NotBlank @Size(max = 120) String fullName,
    @NotBlank @Email @Size(max = 254) String email,
    @NotNull @Size(min = 12) String password) {

  RegisterRequest {
    email = email == null ? null : email.strip();
  }

  /** BCrypt reads no more than 72 bytes. */
  @AssertTrue
  boolean isPasswordShortEnough() {
    return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
  }

  @Override
  public String toString() {
    return "RegisterRequest[password hidden]";
  }

}
