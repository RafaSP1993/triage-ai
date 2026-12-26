package com.triageai.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.triageai.shared.config.InvalidConfigurationException;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class SecurityPropertiesTest {

  @Test
  void aKeyOf32BytesIsAccepted() {
    byte[] key = new byte[32];

    assertThat(new SecurityProperties(Base64.getEncoder().encodeToString(key)).signingKey())
        .contains(key);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "  "})
  void aMissingKeyIsNotAnError(String secret) {
    assertThat(new SecurityProperties(secret).signingKey()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"not*base64", "c2hvcnQ="})
  void anInvalidKeyIsRejectedWithoutShowingIt(String secret) {
    var properties = new SecurityProperties(secret);

    assertThatExceptionOfType(InvalidConfigurationException.class)
        .isThrownBy(properties::signingKey)
        .withMessageContaining("JWT_SECRET")
        .withMessageNotContaining(secret)
        .withNoCause();
    assertThat(properties).asString().doesNotContain(secret);
  }
}
