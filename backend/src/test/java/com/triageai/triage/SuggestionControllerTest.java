package com.triageai.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import com.triageai.support.WebSliceTest;
import com.triageai.user.Role;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebSliceTest(SuggestionController.class)
class SuggestionControllerTest {

  private static final UUID ID = UUID.randomUUID();
  private static final UUID CASE = UUID.randomUUID();
  private static final String PATH = "/api/v1/incidents/" + ID + "/suggestion";

  @Autowired private MockMvcTester mvc;
  @MockitoBean private SuggestionService suggestionService;

  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {"AGENT", "ADMIN"})
  @DisplayName("AC-000-03, AC-006-08: AGENT and ADMIN see the suggestion and ask for it")
  void agentsSeeAndAsk(Role role) {
    var statement =
        new SuggestedStatementResponse(
            "Check it", List.of(new CitedCaseResponse(CASE, "Solved case")));
    given(suggestionService.getSuggestion(ID))
        .willReturn(
            new SuggestionResponse(
                SuggestionStatus.COMPLETED,
                new SuggestedSolutionResponse(
                    List.of(statement), "ollama", "granite", Instant.EPOCH, false)));
    String body =
        """
        {"status": "COMPLETED", "suggestion": {
          "statements": [{"text": "Check it", "cases": [{"id": "%s", "title": "Solved case"}]}],
          "provider": "ollama", "model": "granite", "createdAt": "1970-01-01T00:00:00Z",
          "outdated": false}}
        """
            .formatted(CASE);

    for (var request : List.of(mvc.get().uri(PATH), mvc.post().uri(PATH))) {
      assertThat(request.with(signedInAs(role))).hasStatusOk().bodyJson().isStrictlyEqualTo(body);
    }
    verify(suggestionService).request(any(), eq(ID));
  }

  @Test
  @DisplayName("AC-000-03: a USER neither sees it nor asks")
  void aUserSeesNothing() {
    for (var request : List.of(mvc.get().uri(PATH), mvc.post().uri(PATH))) {
      assertProblem(request.with(signedInAs(Role.USER)), HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    }
    verifyNoInteractions(suggestionService);
  }

  @Test
  @DisplayName("AC-000-02: the suggestion needs a token")
  void needsAToken() {
    for (var request : List.of(mvc.get().uri(PATH), mvc.post().uri(PATH))) {
      assertProblem(request, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
    }
  }

  @Test
  @DisplayName("AC-000-04: each conflict has its code")
  void eachConflictHasItsCode() {
    var failures =
        List.of(
            new SearchNotReadyException(),
            new SuggestionInProgressException(),
            new IncidentResolvedException());
    var codes = List.of("SEARCH_NOT_READY", "SUGGESTION_IN_PROGRESS", "INCIDENT_RESOLVED");
    for (int i = 0; i < failures.size(); i++) {
      willThrow(failures.get(i)).given(suggestionService).request(any(), eq(ID));
      assertProblem(
          mvc.post().uri(PATH).with(signedInAs(Role.AGENT)), HttpStatus.CONFLICT, codes.get(i));
    }
  }

  private static void assertProblem(MockMvcRequestBuilder request, HttpStatus status, String code) {
    assertThat(request)
        .hasStatus(status)
        .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo(code);
  }

  private static RequestPostProcessor signedInAs(Role role) {
    return jwt()
        .jwt(token -> token.subject(UUID.randomUUID().toString()))
        .authorities(new SimpleGrantedAuthority("ROLE_" + role));
  }
}
