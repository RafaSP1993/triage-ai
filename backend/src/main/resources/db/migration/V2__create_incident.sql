create table incident (
    id          uuid         not null,
    source      varchar(20)  not null,
    reporter_id uuid,
    title       varchar(255) not null,
    description text         not null,
    status      varchar(20)  not null,
    type        varchar(30),
    component   varchar(30),
    priority    varchar(30),
    resolution  text,
    resolved_at timestamptz,
    created_at  timestamptz  not null,
    updated_at  timestamptz  not null,
    version     bigint       not null,
    constraint pk_incident primary key (id),
    constraint fk_incident_reporter foreign key (reporter_id) references app_user (id),
    constraint ck_incident_source check (source in ('APPLICATION', 'KAFKA_JIRA')),
    -- Imported incidents never say who reported them.
    constraint ck_incident_reporter check ((source = 'APPLICATION') = (reporter_id is not null)),
    constraint ck_incident_description_length check (char_length(description) <= 32767),
    constraint ck_incident_status check (status in ('OPEN', 'IN_PROGRESS', 'RESOLVED')),
    constraint ck_incident_type check (type in ('BUG', 'IMPROVEMENT', 'NEW_FEATURE', 'TASK')),
    constraint ck_incident_component check (component in (
        'STREAMS', 'CLIENTS', 'BROKER', 'KRAFT', 'CONNECT', 'SECURITY', 'TOOLS',
        'BUILD_AND_TESTS', 'DOCUMENTATION', 'OTHER')),
    constraint ck_incident_priority check (
        priority in ('BLOCKER', 'CRITICAL', 'MAJOR', 'MINOR', 'TRIVIAL')),
    constraint ck_incident_resolution_length check (char_length(resolution) <= 32767),
    -- A reopened incident keeps its resolution, but not the date.
    constraint ck_incident_resolution check (status <> 'RESOLVED' or resolution is not null),
    constraint ck_incident_resolved_at check ((status = 'RESOLVED') = (resolved_at is not null))
);

-- The list of a USER: only their own incidents, newest first.
create index ix_incident_reporter_newest on incident (reporter_id, created_at desc, id desc);
