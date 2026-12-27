package io.github.v4runsharma.identity.internal;

import io.github.v4runsharma.shared.CurrentUser;
import java.util.Collection;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** What Spring Security keeps in the session. The password hash is erased after login. */
class UserPrincipal implements UserDetails, CredentialsContainer {

  private final CurrentUser currentUser;
  private final String email;
  private @Nullable String passwordHash;

  UserPrincipal(User user) {
    this.currentUser = new CurrentUser(user.id(), user.role(), user.customerId());
    this.email = user.email();
    this.passwordHash = user.passwordHash();
  }

  public CurrentUser getCurrentUser() {
    return currentUser;
  }

  @Override
  public String getUsername() {
    return email;
  }

  @Override
  public @Nullable String getPassword() {
    return passwordHash;
  }

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return List.of(new SimpleGrantedAuthority("ROLE_" + currentUser.role().name()));
  }

  @Override
  public void eraseCredentials() {
    passwordHash = null;
  }

}
