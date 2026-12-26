package com.triageai.incident.kafka;

import com.triageai.incident.ImportResult;
import com.triageai.incident.ImportedIncidentService;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/** Imports resolved incidents of Kafka with the solution that its Git history gives. */
@Service
public class KafkaImportService {

  private static final Logger log = LoggerFactory.getLogger(KafkaImportService.class);

  /** Fewer characters do not explain a problem or its solution. */
  private static final int MIN_TEXT = 100;

  private final KafkaImportProperties properties;
  private final KafkaCommits commits;
  private final JiraClient jira;
  private final ImportedIncidentService incidents;

  KafkaImportService(
      KafkaImportProperties properties,
      KafkaCommits commits,
      JiraClient jira,
      ImportedIncidentService incidents) {
    this.properties = properties;
    this.commits = commits;
    this.jira = jira;
    this.incidents = incidents;
  }

  /**
   * Creates or updates the incidents, the last resolved first, until the limit or the end. Can be
   * repeated: what did not change stays as it was, and nothing is deleted. An incident that is not
   * valid is logged by its key, and the rest continue.
   *
   * @throws KafkaImportStoppedException if Jira or Git keeps failing; what was saved stays
   */
  public ImportSummary importIncidents() {
    log.info("Reading the Git history of Kafka.");
    Map<String, String> solutions = commits.readSolutions();
    log.info("Reading the incidents of Kafka from Jira.");
    var counts = new Counts();
    Set<String> seen = new HashSet<>();
    int startAt = 0;
    List<JiraIssue> page = jira.read(startAt);
    while (!page.isEmpty() && counts.imported() < properties.limit()) {
      for (JiraIssue issue : page) {
        // A page can repeat an incident if another one is resolved in the meantime.
        if (counts.imported() < properties.limit() && seen.add(issue.key())) {
          process(issue, solutions.get(issue.key()), counts);
        }
      }
      log.info("{} incidents read.", counts.read);
      startAt += page.size();
      page = counts.imported() < properties.limit() ? jira.read(startAt) : List.of();
    }
    return counts.summary();
  }

  private void process(JiraIssue issue, String solution, Counts counts) {
    counts.read++;
    if (solution == null) {
      counts.skip(SkipReason.NO_COMMIT);
      return;
    }
    String description = IssueMapper.description(issue);
    if (description.length() < MIN_TEXT) {
      counts.skip(SkipReason.SHORT_DESCRIPTION);
      return;
    }
    if (solution.length() < MIN_TEXT) {
      counts.skip(SkipReason.SHORT_SOLUTION);
      return;
    }
    try {
      counts.saved(incidents.save(IssueMapper.map(issue, description, solution)));
    } catch (MalformedIssueException e) {
      counts.failed++;
      log.warn("{} was not imported. {}.", issue.key(), e.getMessage());
    } catch (DataIntegrityViolationException e) {
      counts.failed++;
      // The message of the database can contain the text, so it is not logged.
      log.warn("{} was not imported. The database rejected it.", issue.key());
    }
  }

  private static final class Counts {

    private final Map<ImportResult, Integer> saved = new EnumMap<>(ImportResult.class);
    private final Map<SkipReason, Integer> skipped = new EnumMap<>(SkipReason.class);
    private int read;
    private int failed;

    void saved(ImportResult result) {
      saved.merge(result, 1, Integer::sum);
    }

    void skip(SkipReason reason) {
      skipped.merge(reason, 1, Integer::sum);
    }

    int imported() {
      return saved.values().stream().mapToInt(Integer::intValue).sum();
    }

    ImportSummary summary() {
      return new ImportSummary(
          read,
          saved.getOrDefault(ImportResult.CREATED, 0),
          saved.getOrDefault(ImportResult.UPDATED, 0),
          saved.getOrDefault(ImportResult.UNCHANGED, 0),
          skipped,
          failed);
    }
  }
}
