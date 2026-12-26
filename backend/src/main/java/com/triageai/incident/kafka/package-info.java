/**
 * Import of resolved incidents from the public Jira and Git history of Apache Kafka.
 *
 * <p>Removes personal data before anything leaves this package, and stores through {@link
 * com.triageai.incident.ImportedIncidentService}. Must not know about similarity search.
 */
package com.triageai.incident.kafka;
