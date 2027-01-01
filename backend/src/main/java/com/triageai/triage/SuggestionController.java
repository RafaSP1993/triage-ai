package com.triageai.triage;

import com.triageai.incident.Caller;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Suggested solution")
@RestController
@RequestMapping("/api/v1/incidents/{id}/suggestion")
@PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
@Profile(Profiles.SERVES)
class SuggestionController {

  private final SuggestionService suggestionService;

  SuggestionController(SuggestionService suggestionService) {
    this.suggestionService = suggestionService;
  }

  @GetMapping
  SuggestionResponse getSuggestion(@PathVariable UUID id) {
    return suggestionService.getSuggestion(id);
  }

  @PostMapping
  SuggestionResponse requestSuggestion(Authentication authentication, @PathVariable UUID id) {
    suggestionService.request(Caller.from(authentication), id);
    return suggestionService.getSuggestion(id);
  }
}
