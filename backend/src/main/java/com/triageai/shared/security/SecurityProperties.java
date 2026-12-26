package com.triageai.shared.security;

import com.triageai.shared.config.InvalidConfigurationException;
import java.util.Base64;
import java.util.Optional;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Security settings.
 *
 * @param jwtSecret Base64 of the key that signs the tokens, at least 32 bytes, from {@code
 *     JWT_SECRET}. If blank, a random key is created at startup, so sessions end with a restart.
 */
@ConfigurationProperties("triage.security")
record SecurityProperties(String jwtSecret) {

  private static final int MIN_KEY_BYTES = 32;

  /**
   * Decodes the configured key.
   *
   * @return empty if no key is configured
   * @throws InvalidConfigurationException if it is not Base64 or is too short
   */
  Optional<byte[]> signingKey() {
    if (jwtSecret == null || jwtSecret.isBlank()) {
      return Optional.empty();
    }
    byte[] key;
    try {
      key = Base64.getDecoder().decode(jwtSecret.strip());
    } catch (IllegalArgumentException e) {
      // The cause is dropped on purpose: its message repeats part of the secret.
      throw new InvalidConfigurationException("JWT_SECRET must be valid Base64.");
    }
    if (key.length < MIN_KEY_BYTES) {
      throw new InvalidConfigurationException(
          "JWT_SECRET must have at least 32 bytes before the Base64 encoding.");
    }
    return Optional.of(key);
  }

  /** Keeps the secret out of logs. */
  @Override
  public String toString() {
    return "SecurityProperties[jwtSecret=hidden]";
  }
}
