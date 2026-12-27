package com.triageai.incident;

import com.triageai.user.Role;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.security.core.Authentication;

/** Who makes a request. The role is the one in the token, as in every other access check. */
public record Caller(UUID accountId, Role role) {

  /** Takes the account and the role from the token. */
  public static Caller from(Authentication authentication) {
    Role role =
        Arrays.stream(Role.values())
            .filter(candidate ->
                authentication.getAuthorities().stream()
                    .anyMatch(granted -> ("ROLE_" + candidate).equals(granted.getAuthority())))
            .findFirst()
            .orElseThrow();
    return new Caller(UUID.fromString(authentication.getName()), role);
  }

  /** AGENT and ADMIN work on every incident; a USER only has their own. */
  public boolean handlesEveryIncident() {
    return role != Role.USER;
  }
}
