create table incident_suggestion (
    incident_id    uuid        not null,
    -- Of the last request.
    status         varchar(20) not null,
    requested_at   timestamptz not null,
    -- Of the last valid suggestion, which can be older than the last request.
    -- SHA-256 of the whole text of the incident, to know when it has changed.
    text_hash      char(64),
    provider       varchar(20),
    model          varchar(100),
    prompt_version varchar(20),
    created_at     timestamptz,
    constraint pk_incident_suggestion primary key (incident_id),
    constraint fk_incident_suggestion_incident foreign key (incident_id)
        references incident (id) on delete cascade,
    constraint ck_incident_suggestion_status
        check (status in ('GENERATING', 'COMPLETED', 'NOT_ENOUGH_EVIDENCE', 'NO_VALID_ANSWER',
            'FAILED')),
    constraint ck_incident_suggestion_origin
        check (num_nulls(text_hash, provider, model, prompt_version, created_at) in (0, 5)),
    constraint ck_incident_suggestion_completed
        check (status <> 'COMPLETED' or created_at is not null)
);

create table incident_suggestion_statement (
    incident_id uuid          not null,
    position    integer       not null,
    text        varchar(1000) not null,
    constraint pk_incident_suggestion_statement primary key (incident_id, position),
    constraint fk_incident_suggestion_statement_suggestion foreign key (incident_id)
        references incident_suggestion (incident_id) on delete cascade
);

create table incident_suggestion_citation (
    incident_id       uuid    not null,
    position          integer not null,
    cited_incident_id uuid    not null,
    constraint pk_incident_suggestion_citation
        primary key (incident_id, position, cited_incident_id),
    constraint fk_incident_suggestion_citation_statement foreign key (incident_id, position)
        references incident_suggestion_statement (incident_id, position) on delete cascade,
    constraint fk_incident_suggestion_citation_incident foreign key (cited_incident_id)
        references incident (id) on delete cascade
);
