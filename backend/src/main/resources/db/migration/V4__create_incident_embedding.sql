create extension if not exists vector;

create table incident_embedding (
    incident_id uuid         not null,
    model       varchar(100) not null,
    -- SHA-256 of the prepared text, to know when it has changed.
    text_hash   char(64)     not null,
    embedding   vector(1024) not null,
    created_at  timestamptz  not null,
    constraint pk_incident_embedding primary key (incident_id),
    constraint fk_incident_embedding_incident foreign key (incident_id)
        references incident (id) on delete cascade
);
