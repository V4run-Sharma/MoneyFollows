package io.github.v4runsharma.identity.internal;

import io.github.v4runsharma.shared.ErrorCode;
import io.github.v4runsharma.shared.ProblemWriter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {

  @Bean
  SecurityFilterChain api(HttpSecurity http, ProblemWriter problems) throws Exception {
    return http
        .authorizeHttpRequests(auth -> auth
            .requestMatchers(HttpMethod.POST, "/api/v1/auth/register").permitAll()
            .requestMatchers(HttpMethod.POST, "/api/v1/auth/passkeys/login",
                "/api/v1/auth/passkeys/login/options").permitAll()
            .requestMatchers("/actuator/health").permitAll()
            .anyRequest().authenticated())
        .csrf(csrf -> csrf.spa())
        .formLogin(form -> form
            .loginProcessingUrl("/api/v1/auth/login")
            .usernameParameter("email")
            .successHandler((req, res, auth) -> res.setStatus(204))
            .failureHandler((req, res, ex) -> problems.write(res, ErrorCode.BAD_CREDENTIALS))
            .permitAll())
        .logout(logout -> logout
            .logoutUrl("/api/v1/auth/logout")
            .logoutSuccessHandler((req, res, auth) -> res.setStatus(204)))
        .exceptionHandling(ex -> ex
            .authenticationEntryPoint(
                (req, res, e) -> problems.write(res, ErrorCode.UNAUTHENTICATED))
            .accessDeniedHandler((req, res, e) -> problems.write(res, ErrorCode.FORBIDDEN)))
        .build();
  }

  /** Stores the algorithm in front of each hash, so that a later change is possible. */
  @Bean
  PasswordEncoder passwordEncoder() {
    var encoder =
        (DelegatingPasswordEncoder) PasswordEncoderFactories.createDelegatingPasswordEncoder();
    // For hashes that were stored without the algorithm
    encoder.setDefaultPasswordEncoderForMatches(new BCryptPasswordEncoder());
    return encoder;
  }

  @Bean
  UserDetailsService userDetailsService(UserRepository users) {
    return email -> users.findByEmail(Emails.normalize(email))
        .map(UserPrincipal::new)
        .orElseThrow(() -> new UsernameNotFoundException("No such user"));
  }

}
