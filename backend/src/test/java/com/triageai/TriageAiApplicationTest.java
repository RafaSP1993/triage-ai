package com.triageai;

import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.triage.EvaluationCommand;
import com.triageai.triage.KafkaImportCommand;
import com.triageai.triage.SearchEvaluationCommand;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

class TriageAiApplicationTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        KafkaImportCommand.PROFILE,
        EvaluationCommand.PROFILE,
        SearchEvaluationCommand.PROFILE
      })
  @DisplayName("AC-003-01, AC-004-11, AC-005-09: a command ends when its work is done")
  void aCommandEnds(String profile) {
    var environment = new MockEnvironment();
    environment.setActiveProfiles(profile);

    assertThat(TriageAiApplication.endsAfterItsWork(environment)).isTrue();
  }

  @Test
  void theApplicationKeepsRunning() {
    assertThat(TriageAiApplication.endsAfterItsWork(new MockEnvironment())).isFalse();
  }
}
