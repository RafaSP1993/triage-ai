package com.triageai.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import com.triageai.incident.Caller;
import com.triageai.incident.IncidentClassification;
import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentPriority;
import com.triageai.incident.IncidentType;
import com.triageai.support.WebSliceTest;
import com.triageai.user.Role;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebSliceTest(ClassificationController.class)
class ClassificationControllerTest {

  private static final UUID ACCOUNT = UUID.randomUUID();
  private static final UUID ID = UUID.randomUUID();
  private static final String PATH = "/api/v1/incidents/" + ID + "/classification";
  private static final String VALID =
      """
      {"type": "TASK", "component": "TOOLS", "priority": "MINOR", "version": 3}
      """;
  private static final IncidentClassification VALUES =
      new IncidentClassification(
          IncidentType.TASK, IncidentComponent.TOOLS, IncidentPriority.MINOR);
  private static final ClassificationResponse CORRECTED =
      new ClassificationResponse(
          ClassificationStatus.CORRECTED,
          IncidentType.TASK,
          IncidentComponent.TOOLS,
          IncidentPriority.MINOR,
          new ProposalResponse(
              IncidentType.BUG,
              IncidentComponent.TOOLS,
              IncidentPriority.MAJOR,
              "ollama",
              "granite4.2:3b",
              "v1",
              Instant.parse("2026-01-01T10:00:00Z")),
          4);
  private static final ClassificationResponse PENDING =
      new ClassificationResponse(ClassificationStatus.PENDING, null, null, null, null, 0);

  @Autowired private MockMvcTester mvc;
  @MockitoBean private ClassificationService classificationService;

  @ParameterizedTest
  @EnumSource(Role.class)
  @DisplayName("AC-000-03: every role reads a classification")
  void everyRoleReads(Role role) {
    given(classificationService.getClassification(new Caller(ACCOUNT, role), ID))
        .willReturn(PENDING);

    assertThat(mvc.get().uri(PATH).with(signedInAs(role)))
        .hasStatusOk()
        .bodyJson()
        .isStrictlyEqualTo(
            """
            {"status": "PENDING", "type": null, "component": null, "priority": null,
             "proposal": null, "version": 0}
            """);
  }

  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {"AGENT", "ADMIN"})
  @DisplayName("AC-000-03: AGENT and ADMIN correct and retry")
  void agentsCorrectAndRetry(Role role) {
    var caller = new Caller(ACCOUNT, role);
    given(classificationService.correct(caller, ID, VALUES, 3)).willReturn(CORRECTED);
    given(classificationService.retry(caller, ID)).willReturn(PENDING);

    assertThat(correct(VALID).with(signedInAs(role)))
        .hasStatusOk()
        .bodyJson()
        .isStrictlyEqualTo(
            """
            {"status": "CORRECTED", "type": "TASK", "component": "TOOLS", "priority": "MINOR",
             "proposal": {"type": "BUG", "component": "TOOLS", "priority": "MAJOR",
                          "provider": "ollama", "model": "granite4.2:3b", "promptVersion": "v1",
                          "createdAt": "2026-01-01T10:00:00Z"},
             "version": 4}
            """);
    assertThat(retry().with(signedInAs(role))).hasStatusOk();
  }

  @Test
  @DisplayName("AC-000-03: a USER neither corrects nor retries")
  void aUserNeitherCorrectsNorRetries() {
    for (var request : List.of(correct(VALID), retry())) {
      assertProblem(request.with(signedInAs(Role.USER)), HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    }
    verifyNoInteractions(classificationService);
  }

  @Test
  @DisplayName("AC-000-02: the classification needs a token")
  void needsAToken() {
    for (var request : List.of(mvc.get().uri(PATH), correct(VALID), retry())) {
      assertProblem(request, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
    }
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "{\"component\": \"TOOLS\", \"priority\": \"MINOR\", \"version\": 3} | type",
        "{\"type\": \"BUG\", \"priority\": \"MINOR\", \"version\": 3} | component",
        "{\"type\": \"BUG\", \"component\": \"TOOLS\", \"version\": 3} | priority",
        "{\"type\": \"BUG\", \"component\": \"TOOLS\", \"priority\": \"MINOR\"} | version"
      })
  @DisplayName("AC-000-04: a correction needs the three values and the version")
  void aCorrectionNeedsEverything(String body, String field) {
    assertThat(correct(body).with(signedInAs(Role.AGENT)))
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath("$.errors[0].field")
        .isEqualTo(field);
  }

  @Test
  @DisplayName("AC-000-04: a value outside the catalogue is rejected")
  void rejectsAValueOutsideTheCatalogue() {
    assertThat(correct(VALID.replace("TASK", "EPIC")).with(signedInAs(Role.AGENT)))
        .hasStatus(HttpStatus.BAD_REQUEST);
    verifyNoInteractions(classificationService);
  }

  @Test
  void eachProblemHasItsCode() {
    var agent = new Caller(ACCOUNT, Role.AGENT);
    given(classificationService.getClassification(agent, ID))
        .willThrow(new ClassificationNotFoundException());
    given(classificationService.retry(agent, ID)).willThrow(new ClassificationNotFailedException());
    given(classificationService.correct(agent, ID, VALUES, 3))
        .willThrow(new OptimisticLockingFailureException("old"));
    var asAgent = signedInAs(Role.AGENT);

    assertProblem(
        mvc.get().uri(PATH).with(asAgent), HttpStatus.NOT_FOUND, "CLASSIFICATION_NOT_FOUND");
    assertProblem(retry().with(asAgent), HttpStatus.CONFLICT, "CLASSIFICATION_NOT_FAILED");
    assertProblem(correct(VALID).with(asAgent), HttpStatus.CONFLICT, "CONCURRENT_CHANGE");
  }

  private MockMvcRequestBuilder correct(String body) {
    return mvc.put().uri(PATH).contentType(MediaType.APPLICATION_JSON).content(body);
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
        .jwt(token -> token.subject(ACCOUNT.toString()))
        .authorities(new SimpleGrantedAuthority("ROLE_" + role));
  }
}
