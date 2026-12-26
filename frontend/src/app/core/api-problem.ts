import { HttpErrorResponse } from '@angular/common/http';

import { Problem } from '../api/models';

const UNREACHABLE = 'The server cannot be reached. Try again in a moment.';

function isProblem(body: unknown): body is Problem {
  return (
    typeof body === 'object' &&
    body !== null &&
    'code' in body &&
    typeof body.code === 'string' &&
    'detail' in body &&
    typeof body.detail === 'string'
  );
}

/** Returns the API's own error, or nothing if the answer did not come from the API. */
export function problemOf(error: unknown): Problem | undefined {
  return error instanceof HttpErrorResponse && isProblem(error.error) ? error.error : undefined;
}

/** Returns a message for the user, whatever failed. */
export function messageOf(error: unknown): string {
  return problemOf(error)?.detail ?? UNREACHABLE;
}
