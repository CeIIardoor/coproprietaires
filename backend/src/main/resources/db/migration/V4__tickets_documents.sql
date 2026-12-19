-- Documents et tickets (Kanban)

create table document (
    id           uuid         primary key,
    immeuble_id  uuid         not null references immeuble (id) on delete cascade,
    titre        varchar(200) not null,
    type         varchar(20)  not null check (type in ('PV_AG', 'REGLEMENT', 'CONTRAT', 'DEVIS', 'AUTRE')),
    fichier_url  varchar(500),
    taille_ko    int,
    date_document date        not null,
    created_at   timestamptz  not null default now()
);

create index idx_document_immeuble on document (immeuble_id);

create table ticket (
    id            uuid         primary key,
    immeuble_id   uuid         not null references immeuble (id) on delete cascade,
    lot_id        uuid         references lot (id) on delete set null,
    titre         varchar(200) not null,
    description   text,
    categorie     varchar(30)  not null check (categorie in ('FUITE', 'ASCENSEUR', 'PROPRETE', 'ELECTRICITE', 'SERRURERIE', 'TRAVAUX', 'AUTRE')),
    priorite      varchar(20)  not null check (priorite in ('BASSE', 'NORMALE', 'HAUTE', 'URGENTE')),
    statut        varchar(30)  not null default 'A_TRAITER' check (statut in ('A_TRAITER', 'EN_COURS', 'ATTENTE_FOURNISSEUR', 'RESOLU')),
    cree_par      uuid         references app_user (id) on delete set null,
    assigne_a     uuid         references app_user (id) on delete set null,
    date_creation timestamptz  not null default now(),
    date_cloture  timestamptz
);

create index idx_ticket_immeuble on ticket (immeuble_id);
create index idx_ticket_assigne on ticket (assigne_a);

create table ticket_piece_jointe (
    id          uuid         primary key,
    ticket_id   uuid         not null references ticket (id) on delete cascade,
    nom_fichier varchar(255) not null,
    url         varchar(500) not null,
    created_at  timestamptz  not null default now()
);

create table ticket_historique (
    id             uuid         primary key,
    ticket_id      uuid         not null references ticket (id) on delete cascade,
    ancien_statut  varchar(30),
    nouveau_statut varchar(30)  not null,
    commentaire    varchar(500),
    auteur_id      uuid         references app_user (id) on delete set null,
    date_creation  timestamptz  not null default now()
);

create index idx_ticket_historique_ticket on ticket_historique (ticket_id);
