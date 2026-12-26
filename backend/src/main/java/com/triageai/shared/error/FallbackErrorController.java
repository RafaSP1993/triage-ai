package com.triageai.shared.error;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Answers failures that happen before a controller is reached, such as a URL rejected by the
 * firewall. Without it they would use Spring Boot's own error format.
 */
@Hidden
@RestController
class FallbackErrorController implements ErrorController {

  @RequestMapping("/error")
  ResponseEntity<ProblemDetail> error(HttpServletRequest request) {
    Object attribute = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
    HttpStatus status = attribute instanceof Integer code ? HttpStatus.resolve(code) : null;
    if (status == null) {
      status = HttpStatus.NOT_FOUND;
    }
    return ResponseEntity.status(status).body(ProblemFactory.fromStatus(status));
  }
}
