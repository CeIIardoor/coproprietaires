# Gestion de copropriete (Maroc)

Application web de gestion de copropriete : Spring Boot 4 (Java 25), React 19 + TypeScript + Vite, PostgreSQL 17, Nginx, Docker Compose.

Maquette cliquable couvrant :

- authentification JWT et roles `SYNDIC`, `COPROPRIETAIRE`, `PRESTATAIRE` ;
- immeubles, lots (tantiemes), coproprietaires, documents ;
- finances : tresorerie, budget previsionnel / depenses reelles, appels de fonds, encaissement des paiements, relances ;
- tickets en Kanban (a traiter, en cours, attente fournisseur, resolu) avec assignation, priorite, historique ;
- interface en francais et anglais, adaptee mobile et bureau.

## Structure

```
backend/                 API Spring Boot (Maven)
  src/main/java/ma/copro/
    auth/                Connexion, jeton JWT, /api/auth/me
    user/                Comptes et roles (gestion reservee au syndic)
    immeuble/            Immeubles, lots, coproprietaires
    finance/             Budget, depenses, appels de fonds, paiements, relances
    ticket/              Tickets, historique, assignation, prestataires
    document/            Documents (PV d'AG, reglements, contrats, devis)
    dashboard/           Statistiques selon le role
    config/              Securite, CORS, JWT, comptes et liens de demonstration
  src/main/resources/
    application.yml
    db/migration/        Migrations Flyway
      V1__init_schema.sql            app_user
      V2__core.sql                   immeuble, lot, coproprietaire, proprietaire_lot
      V3__finances.sql               budget, poste_budget, depense, appel_fonds, appel_fonds_ligne, paiement, relance
      V4__tickets_documents.sql      document, ticket, ticket_piece_jointe, ticket_historique
      V5__seed_demo.sql              donnees de demonstration
frontend/                React + TypeScript + Vite, build servi par Nginx
  src/i18n/              Traductions francais / anglais
  src/pages/             Connexion, tableau de bord, immeubles, finances, tickets, documents, utilisateurs
  nginx.conf             Proxy /api vers le backend + fallback SPA
docker-compose.yml       db + backend + frontend
.env.example             Variables d'environnement
```

## Demarrage avec Docker

Prerequis : Docker avec le plugin Compose.

```bash
cp .env.example .env
# Renseigner JWT_SECRET : openssl rand -base64 48
docker compose up -d --build
docker compose ps
```

Application : http://localhost:8088 (ou le port defini par `HTTP_PORT`).

Verification rapide :

```bash
curl http://localhost:8088/actuator/health
curl -X POST http://localhost:8088/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"syndic@demo.ma","password":"Demo@2026"}'
```

## Comptes de demonstration

Crees au demarrage par `DemoDataSeeder` (desactivable avec `DEMO_SEED=false`). Mot de passe commun : `DEMO_PASSWORD` (`Demo@2026` par defaut).

| Email | Role |
|---|---|
| syndic@demo.ma | SYNDIC |
| coproprietaire@demo.ma | COPROPRIETAIRE |
| prestataire@demo.ma | PRESTATAIRE |

## Donnees de demonstration

Deux immeubles : Residence Al Manar (Casablanca, 10 lots, 1000 tantiemes) et Residence Annakhil (Marrakech, 4 lots, 600 tantiemes), 12 coproprietaires, budgets 2026, 22 depenses, 4 appels de fonds (44 lignes), 22 paiements, 9 relances, 8 documents, 7 tickets avec historique. Les tickets et le coproprietaire de demonstration sont relies aux comptes de demonstration au demarrage.

## API

| Methode | Chemin | Acces | Description |
|---|---|---|---|
| POST | `/api/auth/login` | public | Connexion, renvoie un jeton JWT |
| GET | `/api/auth/me` | authentifie | Profil de l'utilisateur connecte |
| GET | `/api/dashboard` | authentifie | Statistiques selon le role |
| GET | `/api/users` | SYNDIC | Liste des comptes |
| POST | `/api/users` | SYNDIC | Creation d'un compte |
| GET | `/api/immeubles` | authentifie | Liste des immeubles avec indicateurs |
| GET | `/api/immeubles/{id}` | authentifie | Fiche immeuble : lots et coproprietaires |
| GET | `/api/documents?immeubleId=` | authentifie | Liste des documents |
| GET | `/api/finances/summary?immeubleId=` | SYNDIC | Tresorerie, encaisse, depenses, impayes, budget vs reel |
| GET | `/api/finances/appels-fonds?immeubleId=` | SYNDIC | Appels de fonds avec lignes, statuts et relances |
| POST | `/api/finances/appels-fonds` | SYNDIC | Nouvel appel de fonds reparti au prorata des tantiemes |
| POST | `/api/finances/appels-fonds/{appelId}/lignes/{ligneId}/paiements` | SYNDIC | Encaisser un paiement (partiel ou total) |
| POST | `/api/finances/appels-fonds/{appelId}/lignes/{ligneId}/relances` | SYNDIC | Envoyer une relance (niveau 1 a 3, simule) |
| GET | `/api/tickets` | authentifie | Tickets (le prestataire ne voit que les siens) |
| GET | `/api/tickets/{id}` | authentifie | Detail, historique, pieces jointes |
| POST | `/api/tickets` | SYNDIC, COPROPRIETAIRE | Creer un ticket |
| PATCH | `/api/tickets/{id}/statut` | SYNDIC, PRESTATAIRE | Changer le statut (journalise dans l'historique) |
| PATCH | `/api/tickets/{id}/assignation` | SYNDIC | Assigner ou retirer un prestataire |
| GET | `/api/tickets/prestataires` | authentifie | Liste des prestataires pour l'assignation |
| GET | `/actuator/health` | public | Etat de sante (base de donnees comprise) |

Le jeton se transmet dans l'en-tete `Authorization: Bearer <jeton>`.

## Regles metier

- Le statut d'une ligne d'appel de fonds n'est pas stocke : il est calcule a partir des paiements et de la date limite (`PAYE`, `A_VENIR`, `PARTIEL`, `EN_RETARD`, `IMPAYE`, `PARTIEL_EN_RETARD`).
- Le montant d'un paiement ne peut pas depasser le reste du.
- Un appel de fonds repartit le montant au prorata des tantiemes ; la derniere ligne absorbe l'arrondi.
- Trois niveaux de relance au maximum par ligne.
- Un prestataire ne voit que les tickets qui lui sont assignes et ne peut modifier que ceux-ci.
- Les ecrans et actions finances sont reserves au syndic, cote interface et cote API.

## Langues et affichage

- Francais (par defaut) et anglais : selecteur FR / EN dans la barre superieure et sur la page de connexion, choix memorise dans le navigateur.
- Mobile : menu lateral coulissant, colonnes Kanban defilantes horizontalement, tableaux defilants.
- Bureau : barre laterale fixe, Kanban sur 4 colonnes.
- Les donnees de demonstration (noms, libelles) restent en francais.

## Developpement local (hors Docker)

- Backend : `cd backend && mvn spring-boot:run` avec une base PostgreSQL accessible et les variables `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` definies.
- Frontend : `cd frontend && npm install && npm run dev` (proxy Vite vers `http://localhost:8080`).

## Production

- Mettre un certificat HTTPS devant Nginx (Let's Encrypt, Certbot ou un reverse proxy existant).
- Changer `JWT_SECRET`, `POSTGRES_PASSWORD`, ajouter l'origine publique dans `CORS_ALLOWED_ORIGINS` et desactiver `DEMO_SEED`.
- Faire des sauvegardes regulieres du volume `pgdata`.
