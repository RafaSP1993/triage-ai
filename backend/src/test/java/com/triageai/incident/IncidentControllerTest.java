package com.triageai.incident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import com.triageai.shared.paging.PageResponse;
import com.triageai.support.WebSliceTest;
import com.triageai.user.Role;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;

@WebSliceTest(IncidentController.class)
class IncidentControllerTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID ID = UUID.randomUUID();
  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
  private static final String TITLE = "Consumer stops";
  private static final String DESCRIPTION = "After a rebalance";
  private static final IncidentResponse INCIDENT =
      new IncidentResponse(
          ID,
          TITLE,
          DESCRIPTION,
          IncidentStatus.OPEN,
          null,
          null,
          null,
          IncidentSource.APPLICATION,
          null,
          null,
          NOW,
          NOW,
          null,
          0);

  @Autowired private MockMvcTester mvc;
  @MockitoBean private IncidentService incidentService;

  @ParameterizedTest
  @EnumSource(Role.class)
  @DisplayName("AC-000-03: every role creates, reads and lists incidents")
  void everyRoleCreatesReadsAndLists(Role role) {
    var caller = new Caller(ACCOUNT, role);
    given(incidentService.create(caller, TITLE, DESCRIPTION)).willReturn(INCIDENT);
    given(incidentService.getIncident(caller, ID)).willReturn(INCIDENT);
    given(incidentService.listIncidents(eq(caller), any(), anyInt(), anyInt()))
        .willReturn(new PageResponse<>(List.of(), 0, 20, 0));

    assertThat(create(TITLE, DESCRIPTION).with(signedInAs(role))).hasStatus(HttpStatus.CREATED);
    assertThat(list("").with(signedInAs(role))).hasStatusOk();
    assertThat(get().with(signedInAs(role)))
        .hasStatusOk()
        .bodyJson()
        .isStrictlyEqualTo(
            """
            {"id": "%s", "title": "Consumer stops", "description": "After a rebalance",
             "status": "OPEN", "type": null, "component": null, "priority": null,
             "source": "APPLICATION", "reporterEmail": null, "resolution": null,
             "createdAt": "2026-01-01T10:00:00Z", "updatedAt": "2026-01-01T10:00:00Z",
             "resolvedAt": null, "version": 0}
            """
                .formatted(ID));
  }

  @Test
  @DisplayName("AC-000-02: incident endpoints need a token")
  void incidentEndpointsNeedAToken() {
    for (var request : List.of(create(TITLE, DESCRIPTION), get(), list(""))) {
      assertProblem(request, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
    }
    verifyNoInteractions(incidentService);
  }

  static Stream<String> invalidTitles() {
    return Stream.of("", "  \n ", "a".repeat(256), "null \0 character");
  }

  static Stream<String> invalidLongTexts() {
    return Stream.of("", "  \n ", "a".repeat(32_768), "null \0 character");
  }

  @ParameterizedTest
  @MethodSource("invalidTitles")
  void createRejectsAnInvalidTitle(String title) {
    assertInvalid(create(title, DESCRIPTION), "title");
  }

  @ParameterizedTest
  @MethodSource("invalidLongTexts")
  void createRejectsAnInvalidDescription(String description) {
    assertInvalid(create(TITLE, description), "description");
  }

  @Test
  void createNamesEveryMissingField() {
    assertInvalid(body(mvc.post().uri("/api/v1/incidents"), Map.of()), "title", "description");
  }

  @Test
  void createAcceptsTheLongestText() {
    String title = "a".repeat(255);
    String description = "a".repeat(32_767);

    assertThat(create(title, description).with(signedInAs(Role.USER)))
        .hasStatus(HttpStatus.CREATED);
    then(incidentService).should().create(new Caller(ACCOUNT, Role.USER), title, description);
  }

  @Test
  void anUnknownIncidentIsNotFound() {
    given(incidentService.getIncident(any(), any())).willThrow(new IncidentNotFoundException());

    assertProblem(get().with(signedInAs(Role.USER)), HttpStatus.NOT_FOUND, "INCIDENT_NOT_FOUND");
  }

  @Test
  @DisplayName("AC-000-05: a page has 20 items by default and no filters")
  void aPageHasTwentyItemsByDefault() {
    assertThat(list("").with(signedInAs(Role.AGENT))).hasStatusOk();

    then(incidentService)
        .should()
        .listIncidents(
            new Caller(ACCOUNT, Role.AGENT),
            new IncidentFilter(null, null, null, null, null, null),
            0,
            20);
  }

  @Test
  @DisplayName("AC-002-04: filters accept several values")
  void filtersAcceptSeveralValues() {
    var request =
        list(
            "status=OPEN&status=IN_PROGRESS&type=BUG&component=KRAFT&priority=MAJOR"
                + "&source=APPLICATION&text=null pointer&page=2&size=50");

    assertThat(request.with(signedInAs(Role.AGENT))).hasStatusOk();
    then(incidentService)
        .should()
        .listIncidents(
            new Caller(ACCOUNT, Role.AGENT),
            new IncidentFilter(
                List.of(IncidentStatus.OPEN, IncidentStatus.IN_PROGRESS),
                List.of(IncidentType.BUG),
                List.of(IncidentComponent.KRAFT),
                List.of(IncidentPriority.MAJOR),
                List.of(IncidentSource.APPLICATION),
                "null pointer"),
            2,
            50);
  }

  @ParameterizedTest
  @CsvSource({
    "status=CLOSED, status",
    "status=OPEN&status=CLOSED, status",
    "type=EPIC, type",
    "component=core, component",
    "priority=HIGH, priority",
    "source=EMAIL, source",
    "text=a%00b, text",
    "size=101, size",
    "size=0, size",
    "page=-1, page",
    "page=x, page"
  })
  @DisplayName("AC-000-05: unknown filter values and pages outside the limits are rejected")
  void unknownFilterValuesAreRejected(String query, String field) {
    assertInvalid(mvc.get().uri(java.net.URI.create("/api/v1/incidents?" + query)), field);
  }

  @Test
  void aTextFilterOverTheLimitIsRejected() {
    assertThat(list("text=" + "a".repeat(200)).with(signedInAs(Role.USER))).hasStatusOk();
    assertInvalid(list("text=" + "a".repeat(201)), "text");
  }

  private MockMvcRequestBuilder create(String title, String description) {
    return body(
        mvc.post().uri("/api/v1/incidents"), Map.of("title", title, "description", description));
  }

  private MockMvcRequestBuilder get() {
    return mvc.get().uri("/api/v1/incidents/{id}", ID);
  }

  private MockMvcRequestBuilder list(String query) {
    return mvc.get().uri("/api/v1/incidents?" + query);
  }

  private static MockMvcRequestBuilder body(MockMvcRequestBuilder request, Object body) {
    return request
        .contentType(MediaType.APPLICATION_JSON)
        .content(JsonMapper.shared().writeValueAsString(body));
  }

  private static RequestPostProcessor signedInAs(Role role) {
    return jwt()
        .jwt(token -> token.subject(ACCOUNT.toString()))
        .authorities(new SimpleGrantedAuthority("ROLE_" + role));
  }

  /** Signs in as an AGENT, who may send any of these requests. */
  private static void assertInvalid(MockMvcRequestBuilder request, String... fields) {
    var result = request.with(signedInAs(Role.AGENT)).exchange();
    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_ERROR");
    assertThat(result)
        .bodyJson()
        .extractingPath("$.errors[*].field")
        .asArray()
        .contains((Object[]) fields);
  }

  private static void assertProblem(MockMvcRequestBuilder request, HttpStatus status, String code) {
    var result = request.exchange();
    assertThat(result).hasStatus(status);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
  }
}
