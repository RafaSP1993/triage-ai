package com.triageai.shared.security;

import java.util.UUID;

/**
 * Tells whether an account still exists. The {@code user} feature implements it, because this
 * package cannot depend on a feature.
 */
public interface AccountDirectory {

  /** Returns whether there is an account with this id. Called once for every signed-in request. */
  boolean exists(UUID accountId);
}
