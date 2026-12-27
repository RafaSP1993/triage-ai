package com.triageai.triage;

import com.triageai.incident.IncidentClassification;

/** What a model answered, and where the answer comes from. */
record Proposal(
    IncidentClassification values, String provider, String model, String promptVersion) {}
