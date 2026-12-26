package com.triageai.user;

import io.swagger.v3.oas.annotations.media.Schema;

/** What an account may do. Sign-up always gives {@link #USER}. */
@Schema(enumAsRef = true)
public enum Role {
  USER,
  AGENT,
  ADMIN
}
