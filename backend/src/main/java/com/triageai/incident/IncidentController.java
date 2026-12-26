package com.triageai.incident;

import com.triageai.shared.paging.PageLimits;
import com.triageai.shared.paging.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Incidents")
@RestController
@RequestMapping("/api/v1/incidents")
class IncidentController {

  private final IncidentService incidentService;

  IncidentController(IncidentService incidentService) {
    this.incidentService = incidentService;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  IncidentResponse createIncident(
      Authentication authentication, @Valid @RequestBody CreateIncidentRequest request) {
    return incidentService.create(
        Caller.from(authentication), request.title(), request.description());
  }

  @PutMapping("/{id}")
  IncidentResponse updateIncident(
      Authentication authentication,
      @PathVariable UUID id,
      @Valid @RequestBody UpdateIncidentRequest request) {
    return incidentService.update(
        Caller.from(authentication), id, request.title(), request.description(), request.version());
  }

  @PutMapping("/{id}/status")
  @PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
  IncidentResponse changeStatus(
      Authentication authentication,
      @PathVariable UUID id,
      @Valid @RequestBody ChangeStatusRequest request) {
    return incidentService.changeStatus(
        Caller.from(authentication), id, request.status(), request.resolution(), request.version());
  }

  @PutMapping("/{id}/resolution")
  @PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
  IncidentResponse correctResolution(
      Authentication authentication,
      @PathVariable UUID id,
      @Valid @RequestBody CorrectResolutionRequest request) {
    return incidentService.correctResolution(
        Caller.from(authentication), id, request.resolution(), request.version());
  }

  @GetMapping("/{id}")
  IncidentResponse getIncident(Authentication authentication, @PathVariable UUID id) {
    return incidentService.getIncident(Caller.from(authentication), id);
  }

  @GetMapping
  PageResponse<IncidentSummaryResponse> listIncidents(
      Authentication authentication,
      @ParameterObject @Valid IncidentFilter filter,
      @RequestParam(defaultValue = "0")
          @Min(value = 0, message = "must be at least 0")
          @Max(value = PageLimits.MAX_PAGE, message = "must be at most {value}")
          int page,
      @RequestParam(defaultValue = PageLimits.DEFAULT_SIZE)
          @Min(value = 1, message = "must be at least 1")
          @Max(value = PageLimits.MAX_SIZE, message = "must be at most {value}")
          int size) {
    return incidentService.listIncidents(Caller.from(authentication), filter, page, size);
  }
}
