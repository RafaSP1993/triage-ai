package com.triageai.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import com.triageai.incident.ComponentCountResponse;
import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentSource;
import com.triageai.incident.IncidentStatus;
import com.triageai.incident.PriorityCountResponse;
import com.triageai.incident.StatusCountResponse;
import com.triageai.support.WebSliceTest;
import com.triageai.triage.ClassificationMetricsResponse;
import com.triageai.user.Role;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebSliceTest(DashboardController.class)
class DashboardControllerTest {

  private static final String PATH = "/api/v1/dashboard";

  @Autowired private MockMvcTester mvc;
  @MockitoBean private DashboardService dashboardService;

  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {"AGENT", "ADMIN"})
  @DisplayName("AC-007-02, AC-007-07: AGENT and ADMIN see the application's incidents by default")
  void agentsSeeTheDashboard(Role role) {
    given(dashboardService.measure(Set.of(IncidentSource.APPLICATION), DashboardPeriod.ALL))
        .willReturn(
            new DashboardResponse(
                List.of(new StatusCountResponse(IncidentStatus.OPEN, 3)),
                List.of(new PriorityCountResponse(null, 2)),
                List.of(new ComponentCountResponse(IncidentComponent.KRAFT, 1)),
                null,
                new ClassificationMetricsResponse(1, 2, 10, 3, 4, 5)));

    assertThat(mvc.get().uri(PATH).with(signedInAs(role)))
        .hasStatusOk()
        .bodyJson()
        .isStrictlyEqualTo(
            """
            {"byStatus": [{"status": "OPEN", "count": 3}],
             "unresolvedByPriority": [{"priority": null, "count": 2}],
             "unresolvedByComponent": [{"component": "KRAFT", "count": 1}],
             "medianResolutionSeconds": null,
             "classification": {"pending": 1, "failed": 2, "proposals": 10, "correctedType": 3,
               "correctedComponent": 4, "correctedPriority": 5}}
            """);
  }

  @Test
  @DisplayName("AC-007-02, AC-007-03: takes several sources and a period")
  void takesSeveralSourcesAndAPeriod() {
    given(dashboardService.measure(any(), any()))
        .willReturn(new DashboardResponse(List.of(), List.of(), List.of(), 5L, null));

    assertThat(
            mvc.get()
                .uri(PATH + "?source=APPLICATION&source=KAFKA_JIRA&period=LAST_7_DAYS")
                .with(signedInAs(Role.AGENT)))
        .hasStatusOk();

    verify(dashboardService).measure(Set.of(IncidentSource.values()), DashboardPeriod.LAST_7_DAYS);
  }

  @ParameterizedTest
  @CsvSource({"source=EMAIL, source", "period=YESTERDAY, period"})
  @DisplayName("AC-000-04: an unknown filter is rejected by its name")
  void rejectsUnknownFilters(String query, String field) {
    MockMvcRequestBuilder request = mvc.get().uri(PATH + "?" + query).with(signedInAs(Role.AGENT));

    assertProblem(request, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(request).bodyJson().extractingPath("$.errors[0].field").isEqualTo(field);
    verifyNoInteractions(dashboardService);
  }

  @Test
  @DisplayName("AC-007-07: a USER does not see the dashboard")
  void aUserSeesNothing() {
    assertProblem(
        mvc.get().uri(PATH).with(signedInAs(Role.USER)), HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    verifyNoInteractions(dashboardService);
  }

  @Test
  @DisplayName("AC-000-02: the dashboard needs a token")
  void needsAToken() {
    assertProblem(mvc.get().uri(PATH), HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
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
