# Gestion de copropriete (Maroc)

Application web de gestion de copropriete : Spring Boot 4 (Java 25), React 19 + TypeScript + Vite, PostgreSQL 17, Nginx, Docker Compose.

Maquette cliquable couvrant :

- authentification JWT et roles `SYNDIC`, `COPROPRIETAIRE`, `PRESTATAIRE`, plus `ADMIN` pour la plateforme ;
- page d'accueil publique sur le domaine principal (presentation du service et demande d'abonnement) et espace d'administration sur `admin.<domaine>` ;
- immeubles, lots (tantiemes), coproprietaires, documents ;
- finances : tresorerie, budget previsionnel / depenses reelles, appels de fonds, encaissement des paiements, relances reelles par email (Resend) ou SMS (Sent) avec journal des envois ;
- tickets en Kanban (a traiter, en cours, attente fournisseur, resolu) avec assignation, priorite, historique et photos (compression + miniature) ;
- interface en francais et anglais, adaptee mobile et bureau.

## Structure

```
backend/                 API Spring Boot (Maven)
  src/main/java/ma/copro/
    auth/                Connexion, jeton JWT, /api/auth/me
    user/                Comptes et roles (gestion reservee au syndic)
    immeuble/            Immeubles, lots, coproprietaires
    admin/               Administration de la plateforme (immeubles, demandes d'abonnement)
    finance/             Budget, depenses, appels de fonds, paiements, relances, journal des envois
    ticket/              Tickets, historique, assignation, prestataires, photos (TicketPhotoService)
    document/            Documents (PV d'AG, reglements, contrats, devis)
    dashboard/           Statistiques selon le role
    email/               Envoi des relances par email via Resend (EmailSender, ResendEmailService)
    sms/                 Envoi des relances par SMS via Sent (SmsSender, SentSmsService)
    storage/             Stockage local des fichiers sur volume Docker (FileStorage, LocalFileStorage)
    disk/                Surveillance du disque : DiskWatcher (email a 75 %) et DiskGuard (suppression a 95 %)
    ratelimit/           Limitation des requetes /api par adresse IP (RateLimitFilter)
    config/              Securite, CORS, JWT, comptes et liens de demonstration
    tenant/              Sous-domaines par immeuble et sous-domaine admin (TenantService), routes publiques
  src/main/resources/
    application.yml
    db/migration/        Migrations Flyway
      V1__init_schema.sql            app_user
      V2__core.sql                   immeuble, lot, coproprietaire, proprietaire_lot
      V3__finances.sql               budget, poste_budget, depense, appel_fonds, appel_fonds_ligne, paiement, relance
      V4__tickets_documents.sql      document, ticket, ticket_piece_jointe, ticket_historique
      V5__seed_demo.sql              donnees de demonstration
      V6__photos_tickets_journal_relances.sql  colonnes photo, table relance_envoi
      V7__multi_tenant.sql          slug des immeubles, immeuble_id des comptes
      V8__admin_et_demandes.sql     role ADMIN, table demande_abonnement, slug admin reserve
frontend/                React + TypeScript + Vite, build servi par Nginx
  src/api/client.ts      Client API (JSON, upload multipart, images authentifiees)
  src/image.ts           Compression des photos dans le navigateur (canvas, JPEG)
  src/i18n/              Traductions francais / anglais
  src/pages/             Page d'accueil, administration, connexion, tableau de bord, immeubles, finances, tickets, documents, utilisateurs
  nginx.conf             Proxy /api vers le backend + fallback SPA (limite 20 Mo)
docker-compose.yml       db + backend + frontend (volumes pgdata et uploads-data)
.env.example             Variables d'environnement
scripts/add-building-cert.sh   Ajoute un sous-domaine au certificat Let's Encrypt (usage manuel)
scripts/cert-queue-agent.sh    Traite les demandes de certificat deposees par l'administration
deploy/systemd/          Unites systemd copro-cert-agent.path / .service (hote)
```

## Demarrage avec Docker

Prerequis : Docker avec le plugin Compose.

```bash
cp .env.example .env
# Renseigner JWT_SECRET : openssl rand -base64 48
docker compose up -d --build
docker compose ps
```

Application : http://localhost:8088 (ou le port defini par `HTTP_PORT`). En local, le domaine principal affiche la page d'accueil publique ; chaque immeuble est servi sur son sous-domaine : http://almanar.localhost:8088 et http://annakhil.localhost:8088 ; l'administration est sur http://admin.localhost:8088 (definir `ADMIN_EMAIL` et `ADMIN_PASSWORD` dans `.env`).

Sur cette machine, Docker tourne dans WSL. Depuis PowerShell, utiliser `wsl --cd /mnt/c/Users/YassineLaouina/Desktop/coproprietaires docker compose down -v`.

Verification rapide :

```bash
curl http://localhost:8088/actuator/health
curl -X POST http://localhost:8088/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"syndic@demo.ma","password":"Demo@2026"}'
```

## Sous-domaines par immeuble

Chaque immeuble a un sous-domaine : `<slug>.<TENANT_BASE_DOMAIN>` (en production `almanar.coproprietaires.ma`, `annakhil.coproprietaires.ma`). Le domaine principal affiche la page d'accueil publique (presentation du service pour les syndics et les agences, formulaire de demande d'abonnement, acces aux immeubles existants).

- Sous-domaine special `admin.<TENANT_BASE_DOMAIN>` (en production `admin.coproprietaires.ma`) : espace d'administration de la plateforme. Ce n'est pas un immeuble ; le slug `admin` est refuse a la creation d'un immeuble.
- Compte administrateur : cree au demarrage par `AdminSeeder` si `ADMIN_EMAIL` et `ADMIN_PASSWORD` (8 caracteres minimum) sont definis et si l'email n'existe pas encore. Un compte `ADMIN` ne peut se connecter que sur le sous-domaine `admin` ; un autre compte y est refuse (403), et un compte `ADMIN` est refuse sur les sous-domaines d'immeubles.

- Le `slug` est stocke dans `immeuble.slug` (minuscules, chiffres et tirets, unique). La migration V7 a mis `almanar` et `annakhil` pour les immeubles de demonstration.
- Chaque compte appartient a un seul immeuble (`app_user.immeuble_id`). La connexion verifie que l'immeuble du sous-domaine correspond au compte.
- Le jeton JWT contient l'immeuble (`immeuble`) ; toutes les API (tableau de bord, immeubles, finances, tickets, documents, utilisateurs) filtrent sur cet immeuble. Un utilisateur ne peut pas lire ni modifier les donnees d'un autre immeuble, meme en changeant l'URL ou l'appel API.
- Les comptes crees par le syndic sont rattaches a son immeuble. Un compte ne peut pas appartenir a deux immeubles.
- Le jeton est stocke par origine dans le navigateur : il faut se connecter sur chaque sous-domaine.
- `TENANT_BASE_DOMAIN` : domaine principal (defaut `localhost` en local, `coproprietaires.ma` en production).
- En production : creer l'enregistrement DNS `*.coproprietaires.ma` vers le serveur, ajouter `*.coproprietaires.ma` a Nginx, et ajouter `https://*.coproprietaires.ma` dans `CORS_ALLOWED_ORIGINS`. Le certificat Let's Encrypt couvre les sous-domaines avec la validation HTTP (`certbot certonly --webroot -w /var/www/certbot -d coproprietaires.ma -d almanar.coproprietaires.ma -d annakhil.coproprietaires.ma`).
- Nouvel immeuble : se connecter sur `admin.coproprietaires.ma`, remplir le formulaire « Nouvel immeuble » (nom, adresse, ville, slug, compte du premier syndic). Le compte syndic est cree et rattache a l'immeuble, et le certificat HTTPS du sous-domaine est ajoute automatiquement (voir la section suivante). Le bloc Nginx `*.coproprietaires.ma` couvre deja tous les sous-domaines ; seul l'enregistrement DNS `*.coproprietaires.ma` est necessaire.
- Demandes d'abonnement : le formulaire de la page d'accueil enregistre une demande (`POST /api/public/demandes`, uniquement sur le domaine principal). L'administration liste les demandes et permet de les marquer « traitee ».

## Certificat automatique des nouveaux immeubles

- Quand l'administration cree un immeuble, le backend depose `<slug>.req` dans `/var/lib/copro/cert-queue` (dossier partage avec l'hote via `CERT_QUEUE_HOST_DIR`, en production `/home/ubuntu/cert-queue`). Il attend ensuite `<slug>.result` pendant `CERT_TIMEOUT_SECONDS` (90 s par defaut).
- Sur l'hote, l'unite systemd `copro-cert-agent.path` surveille le dossier et lance `copro-cert-agent.service`, qui execute `scripts/cert-queue-agent.sh`. Le script lance `scripts/add-building-cert.sh <slug>`, qui ajoute `<slug>.coproprietaires.ma` au certificat Let's Encrypt existant (validation HTTP par webroot), verifie `nginx -t` et recharge Nginx, puis ecrit `OK` ou `ERROR: ...` dans `<slug>.result`. La page d'administration affiche le resultat.
- En cas d'echec, l'immeuble reste cree ; l'administration affiche l'erreur et la commande manuelle `sudo scripts/add-building-cert.sh <slug>`. Le script reste utilisable a la main a tout moment.
- Installation sur le serveur :

```bash
mkdir -p /home/ubuntu/cert-queue && sudo chown 1001:1001 /home/ubuntu/cert-queue
sudo cp deploy/systemd/copro-cert-agent.service deploy/systemd/copro-cert-agent.path /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now copro-cert-agent.path
```

- `.env` de production : `CERT_QUEUE_HOST_DIR=/home/ubuntu/cert-queue`. Le dossier doit etre accessible en ecriture par l'utilisateur du conteneur backend (uid 1001, `app`) et par root pour l'agent.
- Le sous-domaine `admin` se certifie avec le script : `sudo scripts/add-building-cert.sh admin`.

## Envoi des relances (email / SMS)

Chaque relance creee est envoyee reellement si le fournisseur est configure. Chaque tentative est enregistree dans la table `relance_envoi` (destinataire, sujet, contenu, statut `ENVOYE`, `ECHEC`, `NON_CONFIGURE` ou `DESTINATAIRE_ABSENT`, identifiant fournisseur, erreur) et affichee dans le journal des envois de la page Finances.

- **Email (Resend)** : meme fournisseur et meme montage que le projet famonero (`RestClient`, `EmailSender`). Variables : `EMAIL_ENABLED`, `RESEND_API_KEY`, `EMAIL_FROM`, `EMAIL_REPLY_TO`, `PUBLIC_APP_URL`. Sans cle, la relance existe et le journal note `NON_CONFIGURE`.
- **SMS (Sent, API v3)** : `POST /v3/messages` avec `x-api-key`. Variables : `SMS_ENABLED`, `SENT_API_KEY`, `SENT_TEMPLATE_ID` (facultatif, sinon texte libre), `SENT_FROM_NUMBER` (facultatif), `SMS_SANDBOX`. Les numeros locaux (`06...`) sont normalises en `+212...`. Sans cle, le journal note `NON_CONFIGURE`.
- Un echec d'envoi n'annule pas la relance : seul le journal indique le statut et l'erreur.

## Photos des tickets

- Ajout depuis le formulaire de creation ou depuis le detail d'un ticket (`POST /api/tickets/{id}/pieces`, multipart `file`, 10 Mo maximum).
- Le navigateur reduit et compresse la photo (JPEG, 1600 px max) avant envoi.
- Le serveur accepte JPEG/PNG, re-encode l'image en JPEG (1600 px max, qualite 0,82), genere une miniature (320 px, qualite 0,72) et stocke les deux fichiers dans le volume Docker `uploads-data` (`UPLOAD_DIR=/var/lib/copro/uploads`).
- Le detail du ticket affiche les miniatures ; un clic ouvre l'image en grand. Les images passent par l'API avec le jeton (`GET /api/tickets/{id}/pieces/{pieceId}` et `/thumbnail`).

## Surveillance du disque

La surveillance verifie l'utilisation du disque toutes les 5 minutes (`DISK_CHECK_INTERVAL_MS`, 300000 ms par defaut).

- A 75 % (`DISK_ALERT_PERCENT`), un email d'alerte est envoye a `DISK_ALERT_EMAIL` (`laouinayassine@gmail.com` par defaut) via Resend. L'alerte n'est renvoyee qu'apres une baisse sous le seuil puis un nouveau depassement.
- A 95 % (`DISK_GUARD_PERCENT`), `DiskGuard` supprime les fichiers les plus anciens du stockage local jusqu'a repasser sous le seuil. Les lignes en base restent en place ; les photos supprimees renvoient 404.
- `DISK_MONITOR_ENABLED=false` desactive la surveillance.

## Limites de requetes et taille des fichiers

- Limitation par adresse IP sur `/api/` (compteur en memoire, remis a zero au redemarrage). Derriere Nginx, l'adresse reelle est lue dans `X-Real-IP` puis `X-Forwarded-For`.
- `POST /api/auth/login` : 10 requetes par 60 secondes par IP (`RATE_LIMIT_AUTH_MAX_REQUESTS`, `RATE_LIMIT_AUTH_WINDOW_SECONDS`).
- Autres routes `/api/` : 120 requetes par 60 secondes par IP (`RATE_LIMIT_MAX_REQUESTS`, `RATE_LIMIT_WINDOW_SECONDS`).
- Au-dela de la limite : HTTP 429, en-tete `Retry-After` et corps JSON `{"error":"..."}`. `RATE_LIMIT_ENABLED=false` desactive la limitation. Les fichiers statiques ne passent pas par le backend et ne sont pas limites.
- Upload des photos : `UPLOAD_MAX_FILE_SIZE` (10MB par defaut, `spring.servlet.multipart.max-file-size`) et `UPLOAD_MAX_REQUEST_SIZE` (12MB par defaut, `spring.servlet.multipart.max-request-size`). Un fichier trop grand renvoie HTTP 413 avec `{"error":"Fichier trop volumineux (10 Mo maximum)"}`.

## Comptes de demonstration

Crees au demarrage par `DemoDataSeeder` (desactivable avec `DEMO_SEED=false`). Mot de passe commun : `DEMO_PASSWORD` (`Demo@2026` par defaut). Chaque compte appartient a l'immeuble indique ; les comptes de demonstration de l'immeuble sont proposes sur la page de connexion de son sous-domaine.

| Email | Role | Immeuble |
|---|---|---|
| syndic@demo.ma | SYNDIC | almanar |
| coproprietaire@demo.ma | COPROPRIETAIRE | almanar |
| prestataire@demo.ma | PRESTATAIRE | almanar |
| syndic.annakhil@demo.ma | SYNDIC | annakhil |

## Donnees de demonstration

Deux immeubles : Residence Al Manar (Casablanca, 10 lots, 1000 tantiemes) et Residence Annakhil (Marrakech, 4 lots, 600 tantiemes), 12 coproprietaires, budgets 2026, 22 depenses, 4 appels de fonds (44 lignes), 22 paiements, 9 relances, 8 documents, 7 tickets avec historique. Les tickets et le coproprietaire de demonstration sont relies aux comptes de demonstration au demarrage.

## API

| Methode | Chemin | Acces | Description |
|---|---|---|---|
| GET | `/api/public/tenant` | public | Immeuble du sous-domaine (`apex: true` sur le domaine principal, `admin: true` sur `admin`) |
| POST | `/api/public/demandes` | public | Demande d'abonnement depuis la page d'accueil (domaine principal seulement) |
| GET | `/api/admin/immeubles` | ADMIN | Liste des immeubles (sous-domaine admin) |
| POST | `/api/admin/immeubles` | ADMIN | Creer un immeuble et son premier compte syndic |
| GET | `/api/admin/demandes` | ADMIN | Liste des demandes d'abonnement |
| POST | `/api/admin/demandes/{id}/traiter` | ADMIN | Marquer une demande comme traitee |
| GET | `/api/public/immeubles` | public | Liste publique des immeubles (slug, nom, ville) |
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
| POST | `/api/finances/appels-fonds/{appelId}/lignes/{ligneId}/relances` | SYNDIC | Envoyer une relance reelle (niveau 1 a 3, EMAIL ou SMS) et journaliser |
| GET | `/api/finances/journal-envois?immeubleId=` | SYNDIC | 100 derniers envois de relances avec statut |
| GET | `/api/tickets` | authentifie | Tickets (le prestataire ne voit que les siens) |
| GET | `/api/tickets/{id}` | authentifie | Detail, historique, pieces jointes (miniatures) ; le prestataire doit etre assigne |
| POST | `/api/tickets` | SYNDIC, COPROPRIETAIRE | Creer un ticket |
| POST | `/api/tickets/{id}/pieces` | authentifie | Ajouter une photo (multipart `file`, 10 Mo max) ; le prestataire doit etre assigne |
| GET | `/api/tickets/{id}/pieces/{pieceId}` | authentifie | Image envoyee (JPEG) ; le prestataire doit etre assigne |
| GET | `/api/tickets/{id}/pieces/{pieceId}/thumbnail` | authentifie | Miniature (JPEG 320 px) ; le prestataire doit etre assigne |
| PATCH | `/api/tickets/{id}/statut` | SYNDIC, PRESTATAIRE | Changer le statut (journalise dans l'historique) |
| PATCH | `/api/tickets/{id}/assignation` | SYNDIC | Assigner ou retirer un prestataire |
| GET | `/api/tickets/prestataires` | authentifie | Liste des prestataires pour l'assignation |
| GET | `/actuator/health` | public | Etat de sante (base de donnees comprise) |

Le jeton se transmet dans l'en-tete `Authorization: Bearer <jeton>`.

## Regles metier

- Le statut d'une ligne d'appel de fonds n'est pas stocke : il est calcule a partir des paiements et de la date limite (`PAYE`, `A_VENIR`, `PARTIEL`, `EN_RETARD`, `IMPAYE`, `PARTIEL_EN_RETARD`).
- Le montant d'un paiement ne peut pas depasser le reste du.
- Un appel de fonds repartit le montant au prorata des tantiemes ; la derniere ligne absorbe l'arrondi.
- Trois niveaux de relance au maximum par ligne. Chaque relance est tentee sur le canal choisi et tracee dans le journal.
- Un prestataire ne voit que les tickets qui lui sont assignes et ne peut modifier que ceux-ci : liste, detail, photos, upload et statut renvoient 403 pour tout autre ticket.
- Les ecrans et actions finances sont reserves au syndic, cote interface et cote API.
- Les photos de ticket sont re-encodees en JPEG (EXIF retire) et servies uniquement aux utilisateurs authentifies.

## Langues et affichage

- Francais (par defaut) et anglais : selecteur FR / EN dans la barre superieure et sur la page de connexion, choix memorise dans le navigateur.
- Mobile : menu lateral coulissant, colonnes Kanban defilantes horizontalement, tableaux defilants, grille de photos adaptative.
- Bureau : barre laterale fixe, Kanban sur 4 colonnes.
- Les donnees de demonstration (noms, libelles) restent en francais.

## Developpement local (hors Docker)

- Backend : `cd backend && mvn spring-boot:run` avec une base PostgreSQL accessible et les variables `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` definies.
- Frontend : `cd frontend && npm install && npm run dev` (proxy Vite vers `http://localhost:8080`).

## Production

- Mettre un certificat HTTPS devant Nginx (Let's Encrypt, Certbot ou un reverse proxy existant).
- Changer `JWT_SECRET`, `POSTGRES_PASSWORD`, ajouter les origines publiques dans `CORS_ALLOWED_ORIGINS` (`https://coproprietaires.ma,https://*.coproprietaires.ma`), definir `TENANT_BASE_DOMAIN=coproprietaires.ma` et desactiver `DEMO_SEED`.
- Definir `ADMIN_EMAIL` et `ADMIN_PASSWORD` pour le compte administrateur de `admin.coproprietaires.ma`, et ajouter le sous-domaine admin au certificat : `sudo scripts/add-building-cert.sh admin`.
- Installer l'agent de certificat sur l'hote (`CERT_QUEUE_HOST_DIR=/home/ubuntu/cert-queue`, unites systemd `copro-cert-agent.path` et `.service`), voir « Certificat automatique des nouveaux immeubles ».
- Renseigner `RESEND_API_KEY` (domaine expediteur verifie) et `SENT_API_KEY` pour les envois reels.
- Faire des sauvegardes regulieres des volumes `pgdata` et `uploads-data`.
