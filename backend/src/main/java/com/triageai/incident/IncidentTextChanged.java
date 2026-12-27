package com.triageai.incident;

import java.util.UUID;

/**
 * Published inside the transaction that creates an incident or changes its title or description.
 * Saving the same text again does not publish it.
 *
 * @param status the status of the incident at that moment
 */
public record IncidentTextChanged(UUID incidentId, IncidentStatus status) {}
