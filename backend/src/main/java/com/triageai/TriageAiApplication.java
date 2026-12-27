package com.triageai;

import com.triageai.triage.EvaluationCommand;
import com.triageai.triage.KafkaImportCommand;
import com.triageai.triage.SearchEvaluationCommand;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@SpringBootApplication
@ConfigurationPropertiesScan
public class TriageAiApplication {

  /** With one of these, the application does its work and ends. */
  private static final Profiles ONE_COMMAND =
      Profiles.of(
          KafkaImportCommand.PROFILE, EvaluationCommand.PROFILE, SearchEvaluationCommand.PROFILE);

  public static void main(String[] args) {
    var context = SpringApplication.run(TriageAiApplication.class, args);
    if (endsAfterItsWork(context.getEnvironment())) {
      System.exit(SpringApplication.exit(context));
    }
  }

  static boolean endsAfterItsWork(Environment environment) {
    return environment.acceptsProfiles(ONE_COMMAND);
  }
}
