-- Photos des tickets (fichier compresse + miniature) et journal des envois de relances

alter table ticket_piece_jointe
    add column storage_key     varchar(500),
    add column thumbnail_key   varchar(500),
    add column content_type    varchar(100) not null default 'application/octet-stream',
    add column taille_octets   int,
    add column largeur         int,
    add column hauteur         int;

create table relance_envoi (
    id                     uuid         primary key,
    relance_id             uuid         not null references relance (id) on delete cascade,
    canal                  varchar(20)  not null check (canal in ('EMAIL', 'SMS', 'COURRIER')),
    fournisseur            varchar(30),
    destinataire           varchar(255),
    sujet                  varchar(255),
    contenu                text,
    statut                 varchar(20)  not null check (statut in ('ENVOYE', 'ECHEC', 'NON_CONFIGURE', 'DESTINATAIRE_ABSENT')),
    fournisseur_message_id varchar(255),
    erreur                 varchar(500),
    created_at             timestamptz  not null default now()
);

create index idx_relance_envoi_relance on relance_envoi (relance_id);
create index idx_relance_envoi_created on relance_envoi (created_at desc);
