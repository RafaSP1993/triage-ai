import { FieldTree } from '@angular/forms/signals';

/** Moves the focus to the first invalid field, so a keyboard or screen reader user finds it. */
export function focusFirstError(form: FieldTree<unknown>): void {
  form().errorSummary()[0]?.fieldTree().focusBoundControl();
}
