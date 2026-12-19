-- Lot 1 : immeubles, lots, coproprietaires

create table immeuble (
    id              uuid           primary key,
    nom             varchar(150)   not null,
    adresse         varchar(255)   not null,
    ville           varchar(100)   not null,
    nb_lots         int            not null default 0,
    nb_tantiemes    int            not null default 1000,
    solde_ouverture numeric(12, 2) not null default 0,
    created_at      timestamptz    not null default now()
);

create table lot (
    id          uuid         primary key,
    immeuble_id uuid         not null references immeuble (id) on delete cascade,
    numero      varchar(20)  not null,
    type        varchar(20)  not null check (type in ('APPARTEMENT', 'PARKING', 'LOCAL_COMMERCIAL', 'CAVE')),
    etage       int,
    superficie  numeric(8, 2),
    tantiemes   int          not null check (tantiemes > 0),
    unique (immeuble_id, numero)
);

create index idx_lot_immeuble on lot (immeuble_id);

create table coproprietaire (
    id         uuid         primary key,
    user_id    uuid         references app_user (id) on delete set null,
    nom        varchar(100) not null,
    prenom     varchar(100) not null,
    email      varchar(255),
    telephone  varchar(30),
    created_at timestamptz  not null default now()
);

create table proprietaire_lot (
    id                uuid primary key,
    coproprietaire_id uuid not null references coproprietaire (id) on delete cascade,
    lot_id            uuid not null references lot (id) on delete cascade,
    date_debut        date not null default current_date,
    date_fin          date,
    unique (coproprietaire_id, lot_id, date_debut)
);

create index idx_proprietaire_lot_lot on proprietaire_lot (lot_id);
