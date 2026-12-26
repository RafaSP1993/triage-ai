package com.triageai.incident.kafka;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PersonalDataTest {

  /** Every form was seen in the history of Kafka. The names are invented. */
  @ParameterizedTest
  @ValueSource(
      strings = {
        "Reviewers: Ana Pérez <ana@example.com>, Zoe Li",
        "Reviewers: Ana Pérez, Zoe Li",
        "Reviewers: Ana Pérez <ana@example.com>,\n Zoe\nLi <zoe@example.com>",
        "Reviewer: Ana Pérez",
        "reviewers : Ana Pérez",
        "*Reviewers*: Ana Pérez",
        "Reviewers Ana Pérez <ana@example.com>",
        "Reivewers:  Ana Pérez",
        "Reviwers: Ana Pérez",
        "Reviiewers: Ana Pérez",
        "Eviewers: Ana Pérez",
        "Reviewed-by: Ana Pérez",
        "Reviewed by: Ana Pérez",
        "Author: Ana Pérez <ana@example.com>",
        "Authors: Ana Pérez, Zoe Li",
        "Co-authored-by: Ana Pérez <ana@example.com>",
        "Co-Author: Ana Pérez",
        "Authored-by: Ana Pérez",
        "Committer: Ana Pérez <ana@example.com>",
        "Contributors: Ana Pérez, Zoe Li",
        "Signed-off-by: Ana Pérez <ana@example.com>",
        "Reported-by: Ana Pérez",
        "Based on a patch by Ana Pérez <ana@example.com>",
        "Closes #123 from anaperez/KAFKA-1"
      })
  @DisplayName("AC-003-05: lines that name people are removed")
  void linesThatNamePeopleAreRemoved(String people) {
    assertThat(PersonalData.removeFromCommit("Before.\n\n" + people + "\n\nAfter."))
        .matches("Before\\.\\n+After\\.");
  }

  @Test
  @DisplayName("AC-003-05: a list of reviewers at the end of a line is removed")
  void reviewersAtTheEndOfALineAreRemoved() {
    assertThat(PersonalData.removeFromCommit("See the ticket. Reviewers: Ana\n Pérez, Zoe Li"))
        .isEqualTo("See the ticket.");
  }

  @Test
  @DisplayName("AC-003-05: the author of a squashed commit is removed, and its text stays")
  void theAuthorOfASquashedCommitIsRemoved() {
    assertThat(PersonalData.removeFromCommit("98ec7f6 [Ana Pérez] Close the task\n* text [1]"))
        .isEqualTo("98ec7f6 Close the task\n* text [1]");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "This author: field is required",
        "The review: it was long",
        "Review the values before the start",
        "Tested by hand",
        "at java.base@21.0.2/java.lang.Thread.run(Thread.java:1583)",
        "Uses @Override, @Test and {@link Consumer}",
        "Uses `@anything` in code",
        "[2026-01-01 10:00:00] INFO started"
      })
  void theRestStays(String text) {
    assertThat(PersonalData.removeFromCommit(text)).isEqualTo(text);
  }

  @ParameterizedTest
  @CsvSource({
    "Ask ana.perez+kafka@mail.example.com today, Ask [email] today",
    "Said [~ana] and [~accountid:5b10] too, Said [user] and [user] too",
    "Sent by ana@example.com., Sent by [email]."
  })
  @DisplayName("AC-003-06: a mark replaces emails and Jira mentions")
  void aMarkReplacesEmailsAndMentions(String text, String expected) {
    assertThat(PersonalData.removeFromIssue(text)).isEqualTo(expected);
    assertThat(PersonalData.removeFromCommit(text)).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({
    "cc @ana-perez, cc [user]",
    "Thanks to @AnaPerez7 for it, Thanks to [user] for it",
    "(@ana), ([user])"
  })
  @DisplayName("AC-003-06: a mark replaces GitHub mentions in a commit")
  void aMarkReplacesGitHubMentions(String text, String expected) {
    assertThat(PersonalData.removeFromCommit(text)).isEqualTo(expected);
    assertThat(PersonalData.removeFromIssue(text)).isEqualTo(text);
  }
}
