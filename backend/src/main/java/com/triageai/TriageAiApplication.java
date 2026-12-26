package com.triageai;

import com.triageai.triage.KafkaImportCommand;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.core.env.Profiles;

@SpringBootApplication
@ConfigurationPropertiesScan
public class TriageAiApplication {

  public static void main(String[] args) {
    var context = SpringApplication.run(TriageAiApplication.class, args);
    if (context.getEnvironment().acceptsProfiles(Profiles.of(KafkaImportCommand.PROFILE))) {
      System.exit(SpringApplication.exit(context));
    }
  }
}
