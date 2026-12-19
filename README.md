# Gestion de copropriete (Maroc)

Squelette du lot 0 : Spring Boot 4 (Java 25), React 19 + TypeScript + Vite, PostgreSQL 17, Nginx, Docker Compose, avec authentification JWT et roles `SYNDIC`, `COPROPRIETAIRE`, `PRESTATAIRE`.

## Structure

```
backend/                 API Spring Boot (Maven)
  src/main/java/ma/copro/
    auth/                Connexion, jeton JWT, /api/auth/me
    user/                Comptes et roles (gestion reservee au syndic)
    dashboard/           Donnees du tableau de bord selon le role
    config/              Securite, CORS, JWT, comptes de demonstration
  src/main/resources/
    application.yml
    db/migration/        Migrations Flyway
frontend/                React + TypeScript + Vite, build servi par Nginx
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

## API du lot 0

| Methode | Chemin | Acces | Description |
|---|---|---|---|
| POST | `/api/auth/login` | public | Connexion, renvoie un jeton JWT |
| GET | `/api/auth/me` | authentifie | Profil de l'utilisateur connecte |
| GET | `/api/dashboard` | authentifie | Message et statistiques selon le role |
| GET | `/api/users` | SYNDIC | Liste des comptes |
| POST | `/api/users` | SYNDIC | Creation d'un compte (nom, email, telephone, role, mot de passe) |
| GET | `/actuator/health` | public | Etat de sante (base de donnees comprise) |

Le jeton se transmet dans l'en-tete `Authorization: Bearer <jeton>`.

## Developpement local (hors Docker)

- Backend : `cd backend && mvn spring-boot:run` avec une base PostgreSQL accessible et les variables `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` definies.
- Frontend : `cd frontend && npm install && npm run dev` (proxy Vite vers `http://localhost:8080`).

## Production

- Mettre un certificat HTTPS devant Nginx (Let's Encrypt, Certbot ou un reverse proxy existant).
- Changer `JWT_SECRET`, `POSTGRES_PASSWORD` et desactiver `DEMO_SEED`.
- Faire des sauvegardes regulieres du volume `pgdata`.
