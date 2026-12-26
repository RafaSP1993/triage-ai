package com.triageai.incident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import com.triageai.shared.error.ApiException;
import com.triageai.shared.paging.PageResponse;
import com.triageai.support.WebSliceTest;
import com.triageai.user.Role;
import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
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
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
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
          null,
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
             "resolvedAt": null, "jiraKey": null, "jiraUrl": null, "version": 0}
            """
                .formatted(ID));
  }

  @Test
  @DisplayName("AC-000-02: incident endpoints need a token")
  void incidentEndpointsNeedAToken() {
    var requests =
        List.of(
            create(TITLE, DESCRIPTION),
            get(),
            list(""),
            update(TITLE, DESCRIPTION),
            changeStatus("IN_PROGRESS", null),
            correctResolution("Fixed"));
    for (var request : requests) {
      assertProblem(request, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
    }
    verifyNoInteractions(incidentService);
  }

  @ParameterizedTest
  @EnumSource(Role.class)
  @DisplayName("AC-000-03: every role can edit, and the service decides which incidents")
  void everyRoleCanEdit(Role role) {
    given(incidentService.update(new Caller(ACCOUNT, role), ID, TITLE, DESCRIPTION, 3))
        .willReturn(INCIDENT);

    assertThat(update(TITLE, DESCRIPTION).with(signedInAs(role)))
        .hasStatusOk()
        .bodyJson()
        .extractingPath("$.id")
        .isEqualTo(ID.toString());
  }

  @Test
  @DisplayName("AC-000-03: a USER cannot change the status or the resolution")
  void aUserCannotChangeTheStatusOrTheResolution() {
    for (var request : List.of(changeStatus("IN_PROGRESS", null), correctResolution("Fixed"))) {
      assertProblem(request.with(signedInAs(Role.USER)), HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    }
    verifyNoInteractions(incidentService);
  }

  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {"AGENT", "ADMIN"})
  @DisplayName("AC-000-03: AGENT and ADMIN change the status and the resolution")
  void agentsChangeTheStatusAndTheResolution(Role role) {
    var caller = new Caller(ACCOUNT, role);
    given(incidentService.changeStatus(caller, ID, IncidentStatus.RESOLVED, "Fixed", 3))
        .willReturn(INCIDENT);
    given(incidentService.changeStatus(caller, ID, IncidentStatus.IN_PROGRESS, null, 3))
        .willReturn(INCIDENT);
    given(incidentService.correctResolution(caller, ID, "Fixed", 3)).willReturn(INCIDENT);

    for (var request :
        List.of(
            changeStatus("RESOLVED", "Fixed"),
            changeStatus("IN_PROGRESS", null),
            correctResolution("Fixed"))) {
      assertThat(request.with(signedInAs(role)))
          .hasStatusOk()
          .bodyJson()
          .extractingPath("$.id")
          .isEqualTo(ID.toString());
    }
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "  \n "})
  @DisplayName("AC-002-09: resolving needs a resolution")
  void resolvingNeedsAResolution(String resolution) {
    assertInvalid(changeStatus("RESOLVED", resolution), "resolution");
    verifyNoInteractions(incidentService);
  }

  @Test
  void onlyResolvingAcceptsAResolution() {
    assertInvalid(changeStatus("IN_PROGRESS", "Fixed"), "resolution");
  }

  @Test
  void anUnknownStatusIsRejected() {
    assertInvalid(changeStatus("CLOSED", null), "status");
    assertInvalid(changeStatus(null, null), "status");
  }

  @Test
  void everyChangeNeedsAVersion() {
    for (String path : List.of("", "/status", "/resolution")) {
      var request = mvc.put().uri("/api/v1/incidents/" + ID + path);
      assertInvalid(body(request, Map.of()), "version");
    }
  }

  static Stream<ApiException> conflicts() {
    return Stream.of(
        new ImportedReadOnlyException(),
        new IncidentNotOpenException(),
        new InvalidStatusChangeException(),
        new NoResolutionException());
  }

  @ParameterizedTest
  @MethodSource("conflicts")
  @DisplayName("AC-000-04: every conflict has its own code")
  void everyConflictHasItsOwnCode(ApiException conflict) {
    given(incidentService.update(any(), any(), any(), any(), anyLong())).willThrow(conflict);
    String code =
        switch (conflict) {
          case ImportedReadOnlyException _ -> "IMPORTED_READ_ONLY";
          case IncidentNotOpenException _ -> "INCIDENT_NOT_OPEN";
          case InvalidStatusChangeException _ -> "INVALID_STATUS_CHANGE";
          default -> "NO_RESOLUTION";
        };

    assertProblem(
        update(TITLE, DESCRIPTION).with(signedInAs(Role.AGENT)), HttpStatus.CONFLICT, code);
  }

  static Stream<String> invalidTitles() {
    return Stream.of("", "  \n ", "a".repeat(256), "null \0 character");
  }

  static Stream<String> invalidLongTexts() {
    return Stream.of("", "  \n ", "a".repeat(32_768), "null \0 character");
  }

  @ParameterizedTest
  @MethodSource("invalidTitles")
  void invalidTitlesAreRejected(String title) {
    assertInvalid(create(title, DESCRIPTION), "title");
    assertInvalid(update(title, DESCRIPTION), "title");
  }

  @ParameterizedTest
  @MethodSource("invalidLongTexts")
  void invalidLongTextsAreRejected(String text) {
    assertInvalid(create(TITLE, text), "description");
    assertInvalid(update(TITLE, text), "description");
    assertInvalid(changeStatus("RESOLVED", text), "resolution");
    assertInvalid(correctResolution(text), "resolution");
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
    assertInvalid(mvc.get().uri(URI.create("/api/v1/incidents?" + query)), field);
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

  private MockMvcRequestBuilder update(String title, String description) {
    return body(
        mvc.put().uri("/api/v1/incidents/{id}", ID),
        Map.of("title", title, "description", description, "version", 3));
  }

  private MockMvcRequestBuilder changeStatus(String status, String resolution) {
    Map<String, Object> body = new HashMap<>();
    body.put("status", status);
    body.put("resolution", resolution);
    body.put("version", 3);
    return body(mvc.put().uri("/api/v1/incidents/{id}/status", ID), body);
  }

  private MockMvcRequestBuilder correctResolution(String resolution) {
    return body(
        mvc.put().uri("/api/v1/incidents/{id}/resolution", ID),
        Map.of("resolution", resolution, "version", 3));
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
