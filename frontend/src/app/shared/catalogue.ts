import {
  IncidentComponent,
  IncidentPriority,
  IncidentSource,
  IncidentStatus,
  IncidentSummaryResponse,
  IncidentType,
} from '../../api/models';

// Typed as records, so a new value in the API does not compile until it has a name here.

export const STATUSES: Record<IncidentStatus, string> = {
  OPEN: 'Open',
  IN_PROGRESS: 'In progress',
  RESOLVED: 'Resolved',
};

export const TYPES: Record<IncidentType, string> = {
  BUG: 'Bug',
  IMPROVEMENT: 'Improvement',
  NEW_FEATURE: 'New feature',
  TASK: 'Task',
};

export const COMPONENTS: Record<IncidentComponent, string> = {
  STREAMS: 'Streams',
  CLIENTS: 'Clients',
  BROKER: 'Broker',
  KRAFT: 'KRaft',
  CONNECT: 'Connect',
  SECURITY: 'Security',
  TOOLS: 'Tools',
  BUILD_AND_TESTS: 'Build and tests',
  DOCUMENTATION: 'Documentation',
  OTHER: 'Other',
};

export const PRIORITIES: Record<IncidentPriority, string> = {
  BLOCKER: 'Blocker',
  CRITICAL: 'Critical',
  MAJOR: 'Major',
  MINOR: 'Minor',
  TRIVIAL: 'Trivial',
};

export const SOURCES: Record<IncidentSource, string> = {
  APPLICATION: 'TriageAI',
  KAFKA_JIRA: 'Apache Kafka',
};

type Classification = Pick<IncidentSummaryResponse, 'type' | 'component' | 'priority'>;

/** Names the type, component and priority in one line, or says that there are none. */
export function classificationOf({ type, component, priority }: Classification): string {
  const names = [
    type && TYPES[type],
    component && COMPONENTS[component],
    priority && PRIORITIES[priority],
  ].filter((name) => name !== null);
  return names.length > 0 ? names.join(' · ') : 'Not classified';
}
