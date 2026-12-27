package com.triageai.incident;

/** The three values that classify an incident. They always go together. */
public record IncidentClassification(
    IncidentType type, IncidentComponent component, IncidentPriority priority) {}
