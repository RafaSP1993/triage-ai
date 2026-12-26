package com.triageai.user;

import com.triageai.shared.security.TokenService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Checks credentials and opens sessions. */
@Service
public class AuthService {

  private final DaoAuthenticationProvider authenticationProvider;
  private final TokenService tokenService;

  AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokenService) {
    this.authenticationProvider = new DaoAuthenticationProvider(accountsOf(users));
    this.authenticationProvider.setPasswordEncoder(passwordEncoder);
    this.tokenService = tokenService;
  }

  /**
   * Checks the credentials and returns a token valid for 60 minutes.
   *
   * <p>For an unknown email it still checks a dummy hash, so the answer takes a similar time and
   * does not reveal which emails have an account.
   *
   * @throws InvalidCredentialsException if the email is unknown or the password is wrong
   */
  public LoginResponse login(String email, String password) {
    var credentials =
        UsernamePasswordAuthenticationToken.unauthenticated(UserService.normalize(email), password);
    Authentication authentication;
    try {
      authentication = authenticationProvider.authenticate(credentials);
    } catch (BadCredentialsException e) {
      throw new InvalidCredentialsException();
    }
    UserEntity user = ((AccountPrincipal) authentication.getPrincipal()).user();
    return LoginResponse.from(tokenService.issue(user.getId(), user.getRole().name()), user);
  }

  private static UserDetailsService accountsOf(UserRepository users) {
    return email ->
        users
            .findByEmail(email)
            .<UserDetails>map(AccountPrincipal::new)
            .orElseThrow(() -> new UsernameNotFoundException("Unknown email"));
  }
}
