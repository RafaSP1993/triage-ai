package com.triageai.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import com.triageai.incident.IncidentSource;
import com.triageai.support.WebSliceTest;
import com.triageai.user.Role;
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

@WebSliceTest(SimilarIncidentController.class)
class SimilarIncidentControllerTest {

  private static final UUID ID = UUID.randomUUID();
  private static final UUID CASE = UUID.randomUUID();
  private static final String PATH = "/api/v1/incidents/" + ID + "/similar";

  @Autowired private MockMvcTester mvc;
  @MockitoBean private SimilarIncidentService similarIncidentService;

  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {"AGENT", "ADMIN"})
  @DisplayName("AC-000-03: AGENT and ADMIN see similar incidents and retry")
  void agentsSeeSimilarIncidents(Role role) {
    given(similarIncidentService.findSimilar(ID))
        .willReturn(
            new SimilarIncidentsResponse(
                SimilarStatus.READY,
                false,
                List.of(
                    new SimilarIncidentResponse(
                        CASE,
                        "Title",
                        IncidentSource.APPLICATION,
                        null,
                        0.75,
                        "Solved",
                        null,
                        null))));

    assertThat(mvc.get().uri(PATH).with(signedInAs(role)))
        .hasStatusOk()
        .bodyJson()
        .isStrictlyEqualTo(
            """
            {"status": "READY", "nothingToCompare": false, "incidents": [
              {"id": "%s", "title": "Title", "source": "APPLICATION", "component": null,
               "similarity": 0.75, "resolution": "Solved", "jiraKey": null, "jiraUrl": null}]}
            """
                .formatted(CASE));
    assertThat(retry().with(signedInAs(role))).hasStatusOk();
    verify(similarIncidentService).retry(ID);
  }

  @Test
  @DisplayName("AC-000-03: a USER neither sees them nor retries")
  void aUserSeesNothing() {
    for (var request : List.of(mvc.get().uri(PATH), retry())) {
      assertProblem(request.with(signedInAs(Role.USER)), HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    }
    verifyNoInteractions(similarIncidentService);
  }

  @Test
  @DisplayName("AC-000-02: similar incidents need a token")
  void needsAToken() {
    for (var request : List.of(mvc.get().uri(PATH), retry())) {
      assertProblem(request, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
    }
  }

  private MockMvcRequestBuilder retry() {
    return mvc.post().uri(PATH + "/retry");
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
