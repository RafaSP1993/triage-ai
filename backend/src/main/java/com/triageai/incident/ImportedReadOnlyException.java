package com.triageai.incident;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/** Thrown when anyone tries to change an incident that was imported. */
public class ImportedReadOnlyException extends ApiException {

  private static final long serialVersionUID = 1L;

  ImportedReadOnlyException() {
    super(HttpStatus.CONFLICT, "IMPORTED_READ_ONLY", "Imported incidents cannot be changed.");
  }
}
