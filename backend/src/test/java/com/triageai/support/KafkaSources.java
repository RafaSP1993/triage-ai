package com.triageai.support;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.PersonIdent;
import tools.jackson.databind.json.JsonMapper;

/** Invented incidents and commits, served as the Jira and the Git repository of Kafka do. */
public final class KafkaSources implements AutoCloseable {

  /** Exactly as long as a description and a solution must be. */
  public static final String ENOUGH = "x".repeat(100);

  private static final Pattern START = Pattern.compile("startAt=(\\d+)");
  private static final Pattern SIZE = Pattern.compile("maxResults=(\\d+)");

  private final Map<String, Map<String, Object>> issues = new LinkedHashMap<>();
  private final List<FakeServer.Answer> failures = new ArrayList<>();
  private final FakeServer jira = new FakeServer(this::answer);
  private final Git git;
  private int requestsBeforeFailing;

  public KafkaSources(Path folder) throws GitAPIException, IOException {
    git = Git.init().setInitialBranch("trunk").setDirectory(folder.toFile()).call();
    // GitHub allows it too. It is what makes the download small.
    var config = git.getRepository().getConfig();
    config.setBoolean("uploadpack", null, "allowfilter", true);
    config.save();
    commit("MINOR: First commit");
  }

  /** Adds or replaces an incident with valid values, and returns its fields to change them. */
  public Map<String, Object> issue(String key) {
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("summary", "Title of " + key);
    fields.put("description", key + " " + ENOUGH);
    fields.put("issuetype", Map.of("name", "Bug"));
    fields.put("priority", Map.of("name", "Major"));
    fields.put("components", List.of(Map.of("name", "streams")));
    fields.put("created", "2026-01-01T10:00:00.000+0000");
    fields.put("updated", "2026-01-03T10:00:00.000+0000");
    fields.put("resolutiondate", "2026-01-02T10:00:00.000+0000");
    issues.put(key, fields);
    return fields;
  }

  /** Adds an incident and the commit that solves it. */
  public Map<String, Object> solvedIssue(String key) throws GitAPIException {
    commit(key + ": Fix\n\nSolution of " + key + " " + ENOUGH);
    return issue(key);
  }

  public void commit(String message) throws GitAPIException {
    var person = new PersonIdent("Zoe Committer", "zoe@example.com");
    git.commit()
        .setMessage(message)
        .setAuthor(person)
        .setCommitter(person)
        .setSign(false)
        .setAllowEmpty(true)
        .call();
  }

  /** Makes the next requests to Jira fail, one for each answer. */
  public void failNext(FakeServer.Answer... answers) {
    failNextAfter(0, answers);
  }

  /** Lets some requests to Jira work first. */
  public void failNextAfter(int requests, FakeServer.Answer... answers) {
    requestsBeforeFailing = requests;
    failures.addAll(List.of(answers));
  }

  public String jiraUrl() {
    return jira.url();
  }

  public String gitUrl() {
    return git.getRepository().getDirectory().toURI().toString();
  }

  public List<FakeServer.Request> jiraRequests() {
    return jira.requests();
  }

  @Override
  public void close() {
    jira.close();
    git.close();
  }

  private FakeServer.Answer answer(FakeServer.Request request) {
    if (!failures.isEmpty() && requestsBeforeFailing-- <= 0) {
      return failures.removeFirst();
    }
    List<Map<String, Object>> page =
        issues.entrySet().stream()
            .skip(number(START, request.query()))
            .limit(number(SIZE, request.query()))
            .map(issue -> Map.of("key", issue.getKey(), "fields", issue.getValue()))
            .toList();
    return FakeServer.Answer.ok(
        JsonMapper.shared().writeValueAsString(Map.of("total", issues.size(), "issues", page)));
  }

  private static int number(Pattern pattern, String query) {
    Matcher matcher = pattern.matcher(query);
    return matcher.find() ? Integer.parseInt(matcher.group(1)) : 0;
  }
}
