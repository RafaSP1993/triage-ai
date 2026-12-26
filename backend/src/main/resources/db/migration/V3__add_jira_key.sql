alter table incident
    add column jira_key varchar(20),
    -- One row per Kafka incident, however many times the import runs.
    add constraint uq_incident_jira_key unique (jira_key),
    add constraint ck_incident_jira_key check ((source = 'KAFKA_JIRA') = (jira_key is not null));
