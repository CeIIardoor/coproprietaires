-- Role administrateur, sous-domaine admin reserve et demandes d'abonnement.

alter table app_user drop constraint if exists app_user_role_check;
alter table app_user add constraint app_user_role_check
    check (role in ('SYNDIC', 'COPROPRIETAIRE', 'PRESTATAIRE', 'ADMIN'));

create table demande_abonnement (
    id          uuid         primary key,
    agence      varchar(150) not null,
    contact_nom varchar(150) not null,
    email       varchar(255) not null,
    telephone   varchar(30),
    message     text,
    statut      varchar(20)  not null default 'NOUVELLE' check (statut in ('NOUVELLE', 'TRAITEE')),
    created_at  timestamptz  not null default now()
);

create index idx_demande_abonnement_created on demande_abonnement (created_at desc);

alter table immeuble drop constraint if exists chk_immeuble_slug;
alter table immeuble add constraint chk_immeuble_slug
    check (slug ~ '^[a-z0-9]([a-z0-9-]*[a-z0-9])?$' and slug <> 'admin');
