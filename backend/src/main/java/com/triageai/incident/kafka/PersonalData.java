package com.triageai.incident.kafka;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes from a text what identifies a person: emails, mentions and the lines of a commit that
 * name its authors and reviewers. A name written inside a sentence cannot be detected.
 */
final class PersonalData {

  static final String EMAIL_MARK = "[email]";
  static final String USER_MARK = "[user]";

  /** The last part has letters only, so {@code java.base@21.0.2} stays. */
  private static final Pattern EMAIL =
      Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)*\\.[A-Za-z]{2,}");

  private static final Pattern JIRA_MENTION = Pattern.compile("\\[~[^\\]\\r\\n]+]");

  /** Not inside code, an email or an address. */
  private static final Pattern GITHUB_MENTION =
      Pattern.compile("(?<![\\w@.`/])@([A-Za-z\\d](?:[A-Za-z\\d-]{0,38}))(?![\\w-])");

  /** Words after an at sign that are code. Any other is taken for a person, to be safe. */
  private static final Set<String> CODE =
      Set.of(
          "After",
          "AfterAll",
          "AfterClusterStop",
          "AfterEach",
          "ApiKeyVersionsSource",
          "Before",
          "BeforeAll",
          "BeforeClusterStart",
          "BeforeEach",
          "ClusterTemplate",
          "ClusterTest",
          "ClusterTestDefaults",
          "ClusterTests",
          "Deprecated",
          "Disabled",
          "EnumSource",
          "ExtendWith",
          "Flaky",
          "ForAll",
          "Ignore",
          "InterfaceAudience",
          "InterfaceStability",
          "Override",
          "ParameterizedTest",
          "Property",
          "Provide",
          "RunWith",
          "SafeVarargs",
          "SuppressWarnings",
          "Test",
          "Timeout",
          "ValueSource",
          "cluster",
          "code",
          "deprecated",
          "ignore",
          "inheritDoc",
          "link",
          "matrix",
          "mock",
          "nowarn",
          "param",
          "parametrize",
          "return",
          "returns",
          "see",
          "since",
          "tag",
          "throws",
          "unchecked",
          "value");

  /** The start of a line that only names people, with the misspellings found in Kafka. */
  private static final Pattern PEOPLE_LABEL =
      Pattern.compile(
          "^\\W*(?:r?e[iv]+[iewrs]{2,6}(?:ed)?(?:[- ]by)?|(?:co-?)?authors?|(?:co-?)?authored[- ]by"
              + "|committers?|contributors?|(?:signed-off|reported|suggested|tested|acked|approved)"
              + "[- ]by)\\W{0,3}:.*",
          Pattern.CASE_INSENSITIVE);

  /** The same list, but after a sentence in one line. */
  private static final Pattern REVIEWERS_AT_THE_END = Pattern.compile("\\sReviewers?:.*");

  private static final Pattern NAME_WITH_EMAIL = Pattern.compile(".*<[^<>\\s]*@[^<>\\s]*>?.*");

  /** Written by the old merge script. The branch starts with the account of its author. */
  private static final Pattern AUTHOR_BRANCH = Pattern.compile("^Closes #\\d+ from .*");

  /** Also from the merge script: {@code 98ec7f6 [Name] What it did}. */
  private static final Pattern COMMIT_AUTHOR =
      Pattern.compile("^(\\W*[0-9a-f]{7,40}) \\[[^\\]]+]", Pattern.MULTILINE);

  private PersonalData() {}

  /** Replaces emails and Jira mentions with a mark. */
  static String removeFromIssue(String text) {
    String withoutMentions = JIRA_MENTION.matcher(text).replaceAll(quoted(USER_MARK));
    return EMAIL.matcher(withoutMentions).replaceAll(quoted(EMAIL_MARK));
  }

  /** Removes the lines about people, and replaces emails and mentions with a mark. */
  static String removeFromCommit(String text) {
    String withoutPeople = COMMIT_AUTHOR.matcher(withoutPeopleLines(text)).replaceAll("$1");
    String withoutEmails = removeFromIssue(withoutPeople);
    return GITHUB_MENTION.matcher(withoutEmails).replaceAll(PersonalData::markUnlessCode).strip();
  }

  /** A list of people can continue in the next lines, until an empty one. */
  private static String withoutPeopleLines(String text) {
    List<String> kept = new ArrayList<>();
    boolean people = false;
    for (String line : text.lines().toList()) {
      if (line.isBlank()) {
        people = false;
      }
      if (people || AUTHOR_BRANCH.matcher(line).matches()) {
        continue;
      }
      Matcher reviewers = REVIEWERS_AT_THE_END.matcher(line);
      if (PEOPLE_LABEL.matcher(line).matches() || NAME_WITH_EMAIL.matcher(line).matches()) {
        people = true;
      } else if (reviewers.find()) {
        people = true;
        kept.add(line.substring(0, reviewers.start()));
      } else {
        kept.add(line);
      }
    }
    return String.join("\n", kept);
  }

  private static String markUnlessCode(MatchResult mention) {
    return quoted(CODE.contains(mention.group(1)) ? mention.group() : USER_MARK);
  }

  private static String quoted(String replacement) {
    return Matcher.quoteReplacement(replacement);
  }
}
