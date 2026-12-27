create table incident_classification (
    incident_id        uuid        not null,
    status             varchar(20) not null,
    -- Grows each time a classification is asked for, to discard the answers to older requests.
    request            integer     not null,
    -- What the model answered. The current values are in incident.
    proposed_type      varchar(30),
    proposed_component varchar(30),
    proposed_priority  varchar(30),
    provider           varchar(20),
    model              varchar(100),
    prompt_version     varchar(20),
    proposed_at        timestamptz,
    updated_at         timestamptz not null,
    version            bigint      not null,
    constraint pk_incident_classification primary key (incident_id),
    constraint fk_incident_classification_incident foreign key (incident_id)
        references incident (id) on delete cascade,
    constraint ck_incident_classification_status
        check (status in ('PENDING', 'COMPLETED', 'FAILED', 'CORRECTED')),
    constraint ck_incident_classification_type
        check (proposed_type in ('BUG', 'IMPROVEMENT', 'NEW_FEATURE', 'TASK')),
    constraint ck_incident_classification_component
        check (proposed_component in ('BROKER', 'CLIENTS', 'CONNECT', 'STREAMS', 'KRAFT',
            'SECURITY', 'TOOLS', 'BUILD_AND_TESTS', 'DOCUMENTATION', 'OTHER')),
    constraint ck_incident_classification_priority
        check (proposed_priority in ('BLOCKER', 'CRITICAL', 'MAJOR', 'MINOR', 'TRIVIAL')),
    constraint ck_incident_classification_proposal
        check (num_nulls(proposed_type, proposed_component, proposed_priority, provider, model,
            prompt_version, proposed_at) in (0, 7)),
    constraint ck_incident_classification_completed
        check (status <> 'COMPLETED' or proposed_at is not null)
);

-- The incidents that still wait for the model, read when the application starts.
create index ix_incident_classification_pending on incident_classification (updated_at)
    where status = 'PENDING';

-- Incidents created before the classification existed. The imported ones already have values.
insert into incident_classification (incident_id, status, request, updated_at, version)
select id, 'PENDING', 1, now(), 0
from incident
where source = 'APPLICATION';
