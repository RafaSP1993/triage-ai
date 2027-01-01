package com.triageai.incident;

/** How many incidents have a status. */
public record StatusCount(IncidentStatus status, long count) {}
