-- Not called "user" because PostgreSQL reserves that word.
create table app_user (
    id            uuid         not null,
    email         varchar(254) not null,
    password_hash varchar(255) not null,
    role          varchar(20)  not null,
    created_at    timestamptz  not null,
    updated_at    timestamptz  not null,
    version       bigint       not null,
    constraint pk_app_user primary key (id),
    -- Its index also serves the login lookup and the account list, which is ordered by email.
    constraint uq_app_user_email unique (email),
    -- The "C" collation lowers only ASCII letters, so the result does not depend on the server.
    constraint ck_app_user_email_lower_case check (email = lower(email collate "C")),
    constraint ck_app_user_role check (role in ('USER', 'AGENT', 'ADMIN'))
);
