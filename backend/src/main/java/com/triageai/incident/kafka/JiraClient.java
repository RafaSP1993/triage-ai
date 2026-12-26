package com.triageai.incident.kafka;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

/** Reads the fixed incidents of Kafka that have a component, the last resolved first. */
@Component
class JiraClient {

  private static final String SERVER = "The Jira of Apache";
  private static final String QUERY =
      "project = KAFKA AND resolution = Fixed"
          + " AND issuetype in (Bug, Improvement, \"New Feature\", Task)"
          + " AND component is not EMPTY ORDER BY resolutiondate DESC, key DESC";

  /** People and comments are left out on purpose: they are never downloaded. */
  private static final String FIELDS =
      "summary,description,issuetype,priority,components,created,updated,resolutiondate";

  private final RestClient jira;
  private final KafkaImportProperties properties;
  private final RemoteCalls remoteCalls;

  JiraClient(KafkaImportProperties properties, RemoteCalls remoteCalls) {
    var requests =
        new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    requests.setReadTimeout(Duration.ofSeconds(60));
    this.jira = RestClient.builder().baseUrl(properties.jiraUrl()).requestFactory(requests).build();
    this.properties = properties;
    this.remoteCalls = remoteCalls;
  }

  /**
   * Returns one page, empty after the last incident.
   *
   * @param startAt how many incidents to leave out
   */
  List<JiraIssue> read(int startAt) {
    return remoteCalls.call(SERVER, () -> request(startAt));
  }

  private List<JiraIssue> request(int startAt) {
    JsonNode page;
    try {
      page =
          jira.get()
              .uri(uri ->
                  uri.path("/rest/api/2/search")
                      .queryParam("jql", "{jql}")
                      .queryParam("fields", FIELDS)
                      .queryParam("startAt", startAt)
                      .queryParam("maxResults", properties.pageSize())
                      .build(QUERY))
              .retrieve()
              .body(JsonNode.class);
    } catch (RestClientResponseException e) {
      if (e.getStatusCode().is5xxServerError()
          || e.getStatusCode().isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS)) {
        throw new TemporaryFailureException(retryAfter(e.getResponseHeaders()), e);
      }
      throw new KafkaImportStoppedException(
          SERVER + " rejected the request with status " + e.getStatusCode().value() + ".", e);
    } catch (ResourceAccessException e) {
      throw new TemporaryFailureException(null, e);
    } catch (RestClientException e) {
      throw unexpected(e);
    }
    if (page == null || !page.path("issues").isArray()) {
      throw unexpected(null);
    }
    return page.get("issues")
        .valueStream()
        .map(issue -> new JiraIssue(issue.path("key").asString(""), issue.path("fields")))
        .toList();
  }

  private static KafkaImportStoppedException unexpected(@Nullable Throwable cause) {
    return new KafkaImportStoppedException(SERVER + " sent an answer with another format.", cause);
  }

  /** Jira sends seconds. The other valid form, a date, falls back to the normal wait. */
  private static @Nullable Duration retryAfter(@Nullable HttpHeaders headers) {
    String value = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
    return value != null && value.matches("\\d{1,6}")
        ? Duration.ofSeconds(Long.parseLong(value))
        : null;
  }
}
