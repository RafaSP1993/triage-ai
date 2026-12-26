package com.triageai.incident.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.triageai.support.KafkaSources;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class KafkaCommitsTest {

  @TempDir private Path folder;

  private KafkaSources kafka;

  @BeforeEach
  void createRepository() throws Exception {
    kafka = new KafkaSources(folder);
  }

  @AfterEach
  void close() {
    kafka.close();
  }

  @Test
  void readsTheMessageWithoutItsTitleByKey() throws Exception {
    kafka.commit("KAFKA-1: Fix (#10)\n\nFirst line\nSecond line");
    kafka.commit("kafka-2 Other case\n\nText");
    kafka.commit("KAFKA-3, KAFKA-4: Two at once\n\nShared");
    kafka.commit("KAFKA-5: Only a title");
    kafka.commit("MINOR: Names KAFKA-6 in the title\n\nAlso counts");
    kafka.commit("MINOR: No key\n\nMentions KAFKA-7");

    assertThat(read(kafka.gitUrl()).readSolutions())
        .containsOnlyKeys("KAFKA-1", "KAFKA-2", "KAFKA-3", "KAFKA-4", "KAFKA-5", "KAFKA-6")
        .containsEntry("KAFKA-1", "First line\nSecond line")
        .containsEntry("KAFKA-4", "Shared")
        .containsEntry("KAFKA-5", "");
  }

  @Test
  @DisplayName("AC-003-05: chooses the longest message once the lines about people are gone")
  void choosesTheLongestMessage() throws Exception {
    kafka.commit("KAFKA-1: First\n\nThe longest text");
    kafka.commit("KAFKA-1: Second\n\nShort\n\nReviewers: " + "Ana Pérez, ".repeat(10));

    assertThat(read(kafka.gitUrl()).readSolutions()).containsEntry("KAFKA-1", "The longest text");
  }

  @Test
  void ignoresACommitThatUndoesAnother() throws Exception {
    kafka.commit("KAFKA-1: Fix\n\nSolution");
    kafka.commit("Revert \"KAFKA-1: Fix\"\n\nThis was a bad idea for many reasons");
    kafka.commit("revert KAFKA-2\n\nText");

    assertThat(read(kafka.gitUrl()).readSolutions())
        .containsOnlyKeys("KAFKA-1")
        .containsEntry("KAFKA-1", "Solution");
  }

  @RepeatedTest(10) // The deletion used to fail only sometimes.
  @DisplayName("AC-003-05: the folder with the authors is deleted, also after an error")
  void deletesTheTemporaryFolder() throws Exception {
    List<Path> before = temporaryFolders();

    read(kafka.gitUrl()).readSolutions();
    KafkaCommits missing = read(folder.resolve("missing").toUri().toString());

    assertThatThrownBy(missing::readSolutions)
        .isInstanceOf(KafkaImportStoppedException.class)
        .hasMessage("The Git server of Kafka did not answer after 4 attempts.");
    assertThat(temporaryFolders()).isSubsetOf(before);
  }

  private static KafkaCommits read(String gitUrl) {
    var properties =
        new KafkaImportProperties(
            1, "unused", gitUrl, "trunk", 1, Duration.ofMillis(1), Duration.ofMillis(1));
    return new KafkaCommits(properties, new RemoteCalls(properties));
  }

  private static List<Path> temporaryFolders() throws IOException {
    try (var files = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
      return files
          .filter(file -> file.getFileName().toString().startsWith("kafka-commits"))
          .toList();
    }
  }
}
