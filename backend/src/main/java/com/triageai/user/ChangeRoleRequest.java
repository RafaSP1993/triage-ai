package com.triageai.user;

import jakarta.validation.constraints.NotNull;

record ChangeRoleRequest(@NotNull(message = "is required") Role role) {}
