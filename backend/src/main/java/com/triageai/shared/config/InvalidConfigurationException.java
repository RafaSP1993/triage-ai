package com.triageai.shared.config;

/**
 * Thrown at startup when an environment variable is missing or not valid. The application stops and
 * prints only the message.
 *
 * <p>The message names the variable, never its value.
 */
public class InvalidConfigurationException extends RuntimeException {

  public InvalidConfigurationException(String message) {
    super(message);
  }
}
