import { SchemaPath, validate } from '@angular/forms/signals';

import { IncidentResponse } from '../../api/models';

export const MAX_TITLE = 255;
export const MAX_LONG_TEXT = 32_767;
export const MAX_SEARCH = 200;

/**
 * Repeats the rule of the API, only to offer the action when it can work.
 *
 * @param handlesIncidents whether the user is an AGENT or an ADMIN
 */
export function canEdit(incident: IncidentResponse, handlesIncidents: boolean): boolean {
  return incident.source === 'APPLICATION' && (handlesIncidents || incident.status === 'OPEN');
}

/** Rejects a text with nothing but spaces, as the API does, or over the limit. */
export function requiredText(path: SchemaPath<string>, max: number, missing: string): void {
  validate(path, ({ value }) =>
    value().trim() === '' ? { kind: 'required', message: missing } : undefined,
  );
  textLimit(path, max);
}

/**
 * Not maxLength(): it would limit the input itself, and the browser would cut a longer pasted text
 * without telling the user.
 */
export function textLimit(path: SchemaPath<string>, max: number): void {
  validate(path, ({ value }) =>
    value().length > max
      ? { kind: 'tooLong', message: `Use at most ${max.toLocaleString('en')} characters.` }
      : undefined,
  );
}
