package com.triageai.incident.kafka;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.eclipse.jgit.errors.TransportException;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.NullProgressMonitor;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.transport.FilterSpec;
import org.eclipse.jgit.transport.RefSpec;
import org.eclipse.jgit.transport.TagOpt;
import org.eclipse.jgit.transport.Transport;
import org.eclipse.jgit.transport.URIish;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

/** Reads from the Git history of Kafka how each incident was solved. */
@Component
class KafkaCommits {

  private static final Logger log = LoggerFactory.getLogger(KafkaCommits.class);
  private static final String SERVER = "The Git server of Kafka";
  private static final Pattern KEY = Pattern.compile("KAFKA-\\d+", Pattern.CASE_INSENSITIVE);
  private static final String REVERT = "revert";

  private final KafkaImportProperties properties;
  private final RemoteCalls remoteCalls;

  KafkaCommits(KafkaImportProperties properties, RemoteCalls remoteCalls) {
    this.properties = properties;
    this.remoteCalls = remoteCalls;
  }

  /**
   * Returns the solution of each incident by its Jira key: the longest message, without its title
   * or personal data, among the commits whose title names the key. It can be empty. Commits that
   * undo another one do not count.
   *
   * <p>Git sends the authors with the messages, so they are kept in a temporary folder that is
   * always deleted.
   */
  Map<String, String> readSolutions() {
    return remoteCalls.call(SERVER, this::fetchAndRead);
  }

  private Map<String, String> fetchAndRead() {
    Path folder = null;
    try {
      folder = Files.createTempDirectory("kafka-commits");
      try (Repository repository =
          new FileRepositoryBuilder().setGitDir(folder.toFile()).setBare().build()) {
        repository.create(true);
        fetch(repository);
        return read(repository);
      }
    } catch (TransportException e) {
      throw new TemporaryFailureException(null, e);
    } catch (IOException | URISyntaxException e) {
      throw new KafkaImportStoppedException("The Git history of Kafka could not be read.", e);
    } finally {
      if (folder != null) {
        delete(folder);
      }
    }
  }

  /**
   * JGit measures the disk from another thread and can add a file while the folder is being
   * deleted, so one attempt is not always enough.
   */
  private static void delete(Path folder) {
    var policy = RetryPolicy.builder().maxRetries(50).delay(Duration.ofMillis(100)).build();
    try {
      new RetryTemplate(policy).execute(() -> FileSystemUtils.deleteRecursively(folder));
    } catch (RetryException e) {
      log.warn("The temporary folder {} could not be deleted. It has names of authors.", folder);
    }
  }

  /** Asks only for the commits. The files of Kafka would be hundreds of megabytes. */
  private void fetch(Repository repository) throws IOException, URISyntaxException {
    String branch = Constants.R_HEADS + properties.gitBranch();
    try (Transport transport = Transport.open(repository, new URIish(properties.gitUrl()))) {
      transport.setFilterSpec(FilterSpec.fromFilterLine("tree:0"));
      transport.setTagOpt(TagOpt.NO_TAGS);
      transport.setTimeout(60);
      transport.fetch(
          NullProgressMonitor.INSTANCE, List.of(new RefSpec("+" + branch + ":" + branch)));
    }
  }

  private Map<String, String> read(Repository repository) throws IOException {
    Map<String, String> solutions = new HashMap<>();
    try (RevWalk commits = new RevWalk(repository)) {
      Ref branch = repository.exactRef(Constants.R_HEADS + properties.gitBranch());
      commits.markStart(commits.parseCommit(branch.getObjectId()));
      for (RevCommit commit : commits) {
        add(solutions, commit.getFullMessage());
      }
    }
    return solutions;
  }

  private static void add(Map<String, String> solutions, String message) {
    String[] parts = message.strip().split("\\R", 2);
    String title = parts[0];
    if (title.toLowerCase(Locale.ROOT).startsWith(REVERT)) {
      return;
    }
    Matcher key = KEY.matcher(title);
    if (!key.find()) {
      return;
    }
    String solution = parts.length == 1 ? "" : PersonalData.removeFromCommit(parts[1]);
    do {
      solutions.merge(
          key.group().toUpperCase(Locale.ROOT),
          solution,
          (known, other) -> other.length() > known.length() ? other : known);
    } while (key.find());
  }
}
