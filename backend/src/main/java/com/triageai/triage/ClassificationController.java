package com.triageai.triage;

import com.triageai.incident.Caller;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Classification")
@RestController
@RequestMapping("/api/v1/incidents/{id}/classification")
class ClassificationController {

  private final ClassificationService classificationService;

  ClassificationController(ClassificationService classificationService) {
    this.classificationService = classificationService;
  }

  @GetMapping
  ClassificationResponse getClassification(Authentication authentication, @PathVariable UUID id) {
    return classificationService.getClassification(Caller.from(authentication), id);
  }

  @PutMapping
  @PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
  ClassificationResponse correctClassification(
      Authentication authentication,
      @PathVariable UUID id,
      @Valid @RequestBody CorrectClassificationRequest request) {
    return classificationService.correct(
        Caller.from(authentication), id, request.values(), request.version());
  }

  @PostMapping("/retry")
  @PreAuthorize("hasAnyRole('AGENT', 'ADMIN')")
  ClassificationResponse retryClassification(Authentication authentication, @PathVariable UUID id) {
    return classificationService.retry(Caller.from(authentication), id);
  }
}
