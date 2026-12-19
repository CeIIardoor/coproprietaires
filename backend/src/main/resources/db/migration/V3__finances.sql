-- Lot 2 et 3 : budget, depenses, appels de fonds, paiements, relances

create table budget (
    id          uuid        primary key,
    immeuble_id uuid        not null references immeuble (id) on delete cascade,
    annee       int         not null,
    statut      varchar(20) not null check (statut in ('PROJET', 'VOTE', 'CLOTURE')),
    unique (immeuble_id, annee)
);

create table poste_budget (
    id            uuid           primary key,
    budget_id     uuid           not null references budget (id) on delete cascade,
    libelle       varchar(120)   not null,
    montant_prevu numeric(12, 2) not null check (montant_prevu >= 0)
);

create table depense (
    id              uuid           primary key,
    immeuble_id     uuid           not null references immeuble (id) on delete cascade,
    poste_budget_id uuid           references poste_budget (id) on delete set null,
    libelle         varchar(200)   not null,
    fournisseur     varchar(150),
    montant         numeric(12, 2) not null check (montant > 0),
    date_depense    date           not null
);

create index idx_depense_immeuble on depense (immeuble_id);

create table appel_fonds (
    id            uuid           primary key,
    immeuble_id   uuid           not null references immeuble (id) on delete cascade,
    libelle       varchar(150)   not null,
    type          varchar(20)    not null check (type in ('CHARGES_COURANTES', 'TRAVAUX', 'FONDS_RESERVE')),
    montant_total numeric(12, 2) not null check (montant_total > 0),
    date_emission date           not null default current_date,
    date_limite   date           not null,
    statut        varchar(20)    not null default 'EMIS' check (statut in ('BROUILLON', 'EMIS', 'CLOTURE')),
    created_at    timestamptz    not null default now()
);

create index idx_appel_fonds_immeuble on appel_fonds (immeuble_id);

create table appel_fonds_ligne (
    id            uuid           primary key,
    appel_fonds_id uuid          not null references appel_fonds (id) on delete cascade,
    lot_id        uuid           not null references lot (id) on delete cascade,
    montant       numeric(12, 2) not null check (montant >= 0),
    unique (appel_fonds_id, lot_id)
);

create table paiement (
    id            uuid           primary key,
    ligne_id      uuid           not null references appel_fonds_ligne (id) on delete cascade,
    montant       numeric(12, 2) not null check (montant > 0),
    date_paiement date           not null default current_date,
    mode          varchar(20)    not null check (mode in ('VIREMENT', 'ESPECES', 'CHEQUE', 'CARTE')),
    reference     varchar(100),
    created_at    timestamptz    not null default now()
);

create index idx_paiement_ligne on paiement (ligne_id);

create table relance (
    id         uuid        primary key,
    ligne_id   uuid        not null references appel_fonds_ligne (id) on delete cascade,
    niveau     int         not null check (niveau between 1 and 3),
    canal      varchar(20) not null check (canal in ('EMAIL', 'SMS', 'COURRIER')),
    date_envoi timestamptz not null default now()
);

create index idx_relance_ligne on relance (ligne_id);
