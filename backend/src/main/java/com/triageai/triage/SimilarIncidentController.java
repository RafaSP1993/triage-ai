package com.triageai.triage;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Similar incidents")
@RestController
@RequestMapping("/api/v1/incidents/{id}/similar")
@PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
@Profile(Profiles.SERVES)
class SimilarIncidentController {

  private final SimilarIncidentService similarIncidentService;

  SimilarIncidentController(SimilarIncidentService similarIncidentService) {
    this.similarIncidentService = similarIncidentService;
  }

  @GetMapping
  SimilarIncidentsResponse findSimilarIncidents(@PathVariable UUID id) {
    return similarIncidentService.findSimilar(id);
  }

  @PostMapping("/retry")
  SimilarIncidentsResponse retrySimilarIncidents(@PathVariable UUID id) {
    similarIncidentService.retry(id);
    return similarIncidentService.findSimilar(id);
  }
}
