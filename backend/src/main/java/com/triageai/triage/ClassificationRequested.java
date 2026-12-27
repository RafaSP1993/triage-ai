package com.triageai.triage;

import java.util.UUID;

/** Published inside the transaction that leaves a classification pending. */
record ClassificationRequested(UUID incidentId) {}
