package com.triageai.user;

import com.triageai.shared.paging.PageLimits;
import com.triageai.shared.paging.PageResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Users")
@RestController
@RequestMapping("/api/v1/users")
class UserController {

  private final UserService userService;

  UserController(UserService userService) {
    this.userService = userService;
  }

  @SecurityRequirements // Public: no token needed.
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  AccountResponse signUp(@Valid @RequestBody CreateUserRequest request) {
    return userService.signUp(request.email(), request.password());
  }

  @GetMapping("/me")
  AccountResponse ownAccount(@AuthenticationPrincipal Jwt token) {
    return userService.getAccount(UUID.fromString(token.getSubject()));
  }

  @GetMapping
  @PreAuthorize("hasRole('ADMIN')")
  PageResponse<AccountResponse> listAccounts(
      @RequestParam(defaultValue = "0")
          @Min(value = 0, message = "must be at least 0")
          @Max(value = PageLimits.MAX_PAGE, message = "must be at most {value}")
          int page,
      @RequestParam(defaultValue = PageLimits.DEFAULT_SIZE)
          @Min(value = 1, message = "must be at least 1")
          @Max(value = PageLimits.MAX_SIZE, message = "must be at most {value}")
          int size) {
    return userService.listAccounts(page, size);
  }

  @PutMapping("/{id}/role")
  @PreAuthorize("hasRole('ADMIN')")
  AccountResponse changeRole(@PathVariable UUID id, @Valid @RequestBody ChangeRoleRequest request) {
    return userService.changeRole(id, request.role());
  }
}
