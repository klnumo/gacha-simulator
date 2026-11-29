# Gacha Simulator

A loot-box (gacha) simulator with a REST API in Scala (Akka HTTP, Slick, PostgreSQL) and a browser UI with two mini-games, packaged with Docker and described as Azure infrastructure in Bicep.

![Scala 2.13](https://img.shields.io/badge/Scala-2.13-DC322F)
![Akka HTTP](https://img.shields.io/badge/Akka%20HTTP-10.5-0B5567)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED)
[![CI](https://github.com/klnumo/gacha-simulator/actions/workflows/ci.yml/badge.svg)](https://github.com/klnumo/gacha-simulator/actions/workflows/ci.yml)

University project for the Scala and Docker course (5th semester, KazNU).

> TODO: add a live demo link if the Azure deployment is still online.

## Architecture

```text
Browser (HTML/CSS/JS)
        │  REST + static files
        ▼
Scala app :8080  (Akka HTTP routes → services → Slick)
        │
        ▼
PostgreSQL :5432          Redis :6379 (started by Compose, not used by the code yet)
```

The Scala app serves both the API (`/api/...`) and the frontend files. `frontend/Dockerfile` with nginx is an optional separate frontend container.

## Tech stack

| Area | Technologies |
| --- | --- |
| Language | Scala 2.13, sbt 1.9 |
| HTTP | Akka HTTP 10.5, Akka Typed, Circe (JSON) |
| Database | PostgreSQL 16, Slick 3.5, HikariCP |
| Security | BCrypt password hashes, bearer session tokens, admin role |
| Email | Azure Communication Services Email (optional) |
| Frontend | Plain HTML, CSS, JavaScript |
| Tests | ScalaTest |
| Infrastructure | Docker (multi-stage build), Docker Compose, Azure Container Apps via Bicep + `azd` (`azure.yaml`, `infra/`) |

## Features

- **Gacha mechanics.** Four rarities (Legendary 1%, Epic 5%, Rare 20%, Common 74%), hard pity at pull 90, soft pity from pull 75, pity counter reset after a Legendary. Probabilities and pity settings are in `application.conf`.
- **Single and 10x pulls** (160 / 1600 currency). A 10-pull is written to the database in one transactional batch.
- **Users.** Registration with an email verification code, login, bearer token sessions, BCrypt password hashes. Without email settings the code is printed to the log.
- **Collection** with duplicate counts and **statistics** per user (pulls by rarity, history).
- **Levels and XP.** Level up every `level * 1000` XP.
- **Mini-games.** Flappy-style game and Snake in the browser. Scores give currency rewards, with a leaderboard per game (best result per user).
- **Admin API** (`/api/admin/...`, role ADMIN): list users, change role, add or set currency, give items, reset a user, clear the leaderboard.
- **Probability simulation** endpoint: `GET /api/gacha/simulate/{count}`.

## API

| Method | Path | Description |
| --- | --- | --- |
| POST | `/api/users/register`, `/api/users/verify`, `/api/users/login` | Registration, email verification, login |
| POST | `/api/users/create` | Quick user creation (used in examples) |
| GET | `/api/users/{id}` | User profile |
| POST | `/api/gacha/pull` | Pull 1 or 10 items |
| GET | `/api/gacha/items` | Item pool |
| GET | `/api/gacha/simulate/{count}` | Simulate N pulls |
| GET | `/api/collection/{userId}` | User collection |
| GET | `/api/stats/{userId}` | User statistics |
| POST | `/api/games/flappy/reward`, `/api/games/snake/reward` | Game rewards |
| GET | `/api/games/leaderboard/{game}` | Leaderboard |
| GET | `/health` | Health check |

More curl examples: [API_EXAMPLES.md](API_EXAMPLES.md).

## Project structure

```text
gacha-simulator/
├── src/main/scala/com/gacha/
│   ├── Main.scala         # server start, static files
│   ├── routes/            # Akka HTTP routes
│   ├── services/          # gacha logic, users, email
│   ├── database/          # Slick tables and queries
│   └── models/            # domain models and DTOs
├── src/test/scala/        # ScalaTest
├── frontend/              # HTML/CSS/JS UI, mini-games, optional nginx image
├── docker/init-db.sql     # schema and seed data
├── infra/                 # Bicep templates for Azure Container Apps
├── Dockerfile             # multi-stage build (sbt stage → JRE 17)
└── docker-compose.yml     # PostgreSQL, Redis, app, nginx
```

## Running locally

```bash
cp .env.example .env   # set DATABASE_PASSWORD
docker compose up --build
```

Open http://localhost:8080 (the app also serves the UI). The optional nginx frontend runs on http://localhost:3000.

With sbt (JDK 17, PostgreSQL running):

```bash
export DATABASE_URL=jdbc:postgresql://localhost:5432/gacha_db DATABASE_USER=gacha_user DATABASE_PASSWORD=changeme
sbt run
```

### Environment variables

| Variable | Purpose |
| --- | --- |
| `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD` | PostgreSQL connection (password has no default) |
| `AZURE_COMMUNICATION_CONNECTION_STRING`, `EMAIL_SENDER_ADDRESS` | Verification emails (optional) |

### Azure deployment

`azure.yaml` and `infra/*.bicep` describe Azure Container Apps, Container Registry, Log Analytics, Storage and Communication Services. Secrets and names come from `azd` environment values: `GACHA_DB_PASSWORD`, `EMAIL_CONNECTION_STRING`, `EMAIL_SENDER_ADDRESS`, `CUSTOM_DOMAIN_NAME`, `MANAGED_CERT_NAME`, `MANAGED_CERT_WWW_NAME`.

```bash
azd env set GACHA_DB_PASSWORD <password>
azd up
```

## Tests

```bash
sbt test
```

`GachaServiceTest` checks a single pull, the guaranteed Legendary at the pity limit, pull cost and the rarity distribution of a 10 000-pull simulation. CI runs `sbt test`, then checks the Compose file and builds the Docker image.

## My role

> TODO: confirm whether this was a solo project and describe your part.

## Кратко на русском

Симулятор гача-механики: REST API на Scala (Akka HTTP, Slick, PostgreSQL) и веб-интерфейс с двумя мини-играми.
Вероятности редкостей, soft/hard pity, коллекция, статистика, уровни, лидерборд и админ-API.
Регистрация с кодом подтверждения по email (Azure Communication Services, без настроек код пишется в лог).
Запуск: `cp .env.example .env && docker compose up --build`, затем http://localhost:8080. Тесты: `sbt test`.
