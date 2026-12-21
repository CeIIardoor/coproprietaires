-- Separation par immeuble : sous-domaine (slug) et rattachement des comptes.

alter table immeuble add column slug varchar(63);

update immeuble set slug = 'almanar' where id = '11111111-1111-1111-1111-111111111101';
update immeuble set slug = 'annakhil' where id = '11111111-1111-1111-1111-111111111102';
update immeuble set slug = 'immeuble-' || left(replace(id::text, '-', ''), 8) where slug is null;

alter table immeuble alter column slug set not null;
alter table immeuble add constraint chk_immeuble_slug check (slug ~ '^[a-z0-9]([a-z0-9-]*[a-z0-9])?$');
create unique index uq_immeuble_slug on immeuble (slug);

alter table app_user add column immeuble_id uuid references immeuble (id) on delete set null;
create index idx_app_user_immeuble on app_user (immeuble_id);

-- Comptes deja relies a un coproprietaire : immeuble de leurs lots.
update app_user u set immeuble_id = (
    select l.immeuble_id
    from coproprietaire c
    join proprietaire_lot pl on pl.coproprietaire_id = c.id
    join lot l on l.id = pl.lot_id
    where c.user_id = u.id
    order by pl.date_debut desc
    limit 1)
where u.immeuble_id is null;

-- Autres comptes existants : premier immeuble de demonstration.
update app_user set immeuble_id = (select id from immeuble where slug = 'almanar')
where immeuble_id is null;
