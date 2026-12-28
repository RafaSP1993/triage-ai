package com.triageai.incident;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class IncidentTextTest {

  @Test
  void shortDescriptionsStayWhole() {
    assertThat(text("12345").startOfDescription(5)).isEqualTo("12345");
    assertThat(text("123456").startOfDescription(5)).isEqualTo("12345");
  }

  @Test
  @DisplayName("the cut never splits an emoji")
  void theCutNeverSplitsACharacter() {
    assertThat(text("1234😀6").startOfDescription(5)).isEqualTo("1234");
    assertThat(text("123😀6").startOfDescription(5)).isEqualTo("123😀");
  }

  private static IncidentText text(String description) {
    return new IncidentText(UUID.randomUUID(), "Title", description);
  }
}
