package com.triageai.dashboard;

import com.triageai.incident.IncidentSource;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Set;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Dashboard")
@RestController
@RequestMapping("/api/v1/dashboard")
@PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
class DashboardController {

  private final DashboardService dashboardService;

  DashboardController(DashboardService dashboardService) {
    this.dashboardService = dashboardService;
  }

  @GetMapping
  DashboardResponse getDashboard(
      @RequestParam(defaultValue = "APPLICATION") Set<IncidentSource> source,
      @RequestParam(defaultValue = "ALL") DashboardPeriod period) {
    return dashboardService.measure(source, period);
  }
}
