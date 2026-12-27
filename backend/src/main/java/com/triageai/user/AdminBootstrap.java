package com.triageai.user;

import com.triageai.shared.config.InvalidConfigurationException;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Creates the first ADMIN at startup, or stops the application if its settings are not valid. The
 * commands to import and to evaluate have nothing to do with accounts, so they leave this out.
 */
@Component
@Profile("!import & !evaluate")
class AdminBootstrap implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

  private final AdminProperties properties;
  private final UserService userService;
  private final Validator validator;

  AdminBootstrap(AdminProperties properties, UserService userService, Validator validator) {
    this.properties = properties;
    this.userService = userService;
    this.validator = validator;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (userService.hasAdmin()) {
      return;
    }
    boolean hasEmail = StringUtils.hasText(properties.email());
    boolean hasPassword = StringUtils.hasText(properties.password());
    if (!hasEmail && !hasPassword) {
      log.warn(
          "There is no ADMIN. Set ADMIN_EMAIL and ADMIN_PASSWORD and restart to create the first"
              + " one.");
      return;
    }
    if (!hasEmail) {
      throw new InvalidConfigurationException("ADMIN_PASSWORD is set but ADMIN_EMAIL is not.");
    }
    if (!hasPassword) {
      throw new InvalidConfigurationException("ADMIN_EMAIL is set but ADMIN_PASSWORD is not.");
    }
    requireValid("ADMIN_EMAIL", "email", properties.email());
    requireValid("ADMIN_PASSWORD", "password", properties.password());
    createAdmin();
  }

  private void createAdmin() {
    try {
      userService.createAdmin(properties.email(), properties.password());
      log.info("Created the first ADMIN from ADMIN_EMAIL.");
    } catch (EmailAlreadyUsedException e) {
      // Anyone could have registered the address first, so that account is never promoted.
      throw new InvalidConfigurationException(
          "ADMIN_EMAIL already belongs to an account that is not an ADMIN. Use another email.");
    }
  }

  /** Applies the rules of the sign-up, so both ways of creating an account agree. */
  private void requireValid(String variable, String field, String value) {
    validator.validateValue(CreateUserRequest.class, field, value).stream()
        .findFirst()
        .ifPresent(violation -> {
          throw new InvalidConfigurationException(variable + " " + violation.getMessage() + ".");
        });
  }
}
