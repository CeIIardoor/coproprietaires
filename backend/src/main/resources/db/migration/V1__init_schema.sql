create table app_user (
    id            uuid         primary key,
    email         varchar(255) not null unique,
    password_hash varchar(255) not null,
    full_name     varchar(255) not null,
    phone         varchar(30),
    role          varchar(20)  not null check (role in ('SYNDIC', 'COPROPRIETAIRE', 'PRESTATAIRE')),
    enabled       boolean      not null default true,
    created_at    timestamptz  not null default now()
);

create index idx_app_user_role on app_user (role);
