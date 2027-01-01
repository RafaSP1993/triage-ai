package com.triageai.incident;

/** How many incidents have a status. */
public record StatusCountResponse(IncidentStatus status, long count) {}
