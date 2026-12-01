# Flashcard Study Application

A web-based study tool for organizing flashcards into decks and reviewing them through a priority-based scheduling algorithm. The backend is a set of Spring Boot services, each with its own data in PostgreSQL, communicating through RabbitMQ events behind an nginx gateway. The frontend is a single-page application in plain HTML, CSS, and JavaScript.

## Features

- User accounts (signup, login, logout); each user sees and studies only their own decks
- Create, edit, and delete decks and cards through a browser-based interface
- Study mode presents cards in priority order, scheduled in the browser; progress is saved in the background
- Mark a card for earlier re-review during a session
- Navigate backward and forward through previously viewed cards without affecting the scheduler
- Session coverage display tracks unique cards seen per session
- Generate a starter deck: pick a topic and AI (Google Gemini) writes 15 cards, saved as your own deck and opened straight into study; it stays fully editable
- Progress page lists recent study sessions per deck: cards reviewed, cards flagged for review, and the flag rate
- Analytics page shows anonymous, system-wide usage: all-time totals, the last 7 days, and the busiest hours of the day
- Data persists across sessions via PostgreSQL

## Tech Stack

- **Backend:** Java 21, Spring Boot 4, Spring Data JPA
- **Database:** PostgreSQL
- **Messaging:** RabbitMQ
- **AI:** Google Gemini, through Google's GenAI Java library
- **Frontend:** HTML, CSS, JavaScript (ES6 modules)
- **Build:** Maven Wrapper
- **Testing:** JUnit 6, Mockito, Spring Boot Test
- **CI/CD:** GitHub Actions (tests for each service; the Railway deploy job is currently paused)
- **Local environment:** Docker Compose, nginx (gateway)

## Running Locally

**Prerequisites:** Docker Desktop (running)

From the repository root:

```
docker compose up --build
```

Open [http://localhost:8080](http://localhost:8080).

This starts seven containers: PostgreSQL, RabbitMQ, the deck service, the user service, the Review Insights service, the Analytics service, and an nginx gateway. The gateway serves the frontend, forwards `/api/users/` requests to the user service, `/api/insights/` requests to the Review Insights service, `/api/analytics/` requests to the Analytics service, and all other `/api/` requests to the deck service; it is the only port exposed to the network. It looks each service up per request, so if one service is down only its own requests fail and the rest of the site keeps working. The RabbitMQ management dashboard is at [http://localhost:15672](http://localhost:15672) (login `flashcards` / `flashcards`), reachable from this machine only. The database starts empty: `db/init.sql` creates each service's schema and login, and the deck service seeds sample decks on first run.

**Optional, for the AI deck generator:** copy `.env.example` to `.env` (which git ignores) and set `GEMINI_API_KEY` to a key from Google AI Studio. Without it the app runs normally and only deck generation is unavailable.

To stop: `Ctrl+C`, or `docker compose down`. To also wipe the database and RabbitMQ's queues: `docker compose down -v`.

After pulling changes that alter a table (for example a new required column), run `docker compose down -v` once before starting again: tables are created and updated automatically at startup, but a required column cannot be added to rows that already exist.

In local development every account gets three sample decks the first time it opens its deck list (the `dev` profile set in `docker-compose.yml`). Real deployments run without that profile, so new users start with no decks.

## Running Tests

From the `services` directory, all services:

```
./mvnw test
```

One service (plus any shared modules it depends on):

```
./mvnw -pl user-service -am test
```

## Project Structure

```
flashcards/
├── frontend/                 HTML, CSS, JS modules (served by the gateway)
├── gateway/                  nginx image: serves frontend, routes /api/ to services
│   ├── Dockerfile            Builds nginx with the frontend and routing built in
│   └── default.conf.template Routes; service addresses filled in from environment variables
├── services/                 One folder per microservice
│   ├── pom.xml               Parent build: shared versions, builds all modules
│   ├── common/               Shared library: JWT validation and event classes (contracts only, no business logic)
│   ├── deck-service/         Spring Boot: decks, cards, study mode, AI deck generation
│   │   ├── Dockerfile
│   │   └── src/
│   │       ├── main/java/    Controllers, services, models, messaging, generation
│   │       └── test/         JUnit and MockMvc tests
│   ├── user-service/         Spring Boot: accounts, signup, login
│   ├── review-insights-service/  Spring Boot: per-session study progress, from study events
│   └── analytics-service/    Spring Boot: anonymous, system-wide usage totals, from study events
├── db/init.sql               Database setup: one schema and login per service
├── docker-compose.yml        Local environment: postgres, rabbitmq, services, gateway
├── .env.example              Template for the git-ignored .env (the Gemini API key)
└── .github/workflows/        CI/CD pipeline
```

## Documentation

This project started as a single application and was restructured into separate services. The original single-app version, including its BRD and sprint notes, is preserved in the [v1.0-dsa-final release](https://github.com/SeanMPeake/flashcards/releases/tag/v1.0-dsa-final).

## How Study Works

Study runs in the browser. Opening a deck loads all its cards once; the card with the lowest priority comes next, and after each review its priority grows by the deck size (or half the deck size when marked for review). No server call is needed between cards, so the deck service keeps no study state.

New priorities are saved to the deck service in batches (every 5 cards and when leaving study). If the server can't be reached, studying continues and the save is retried with exponential backoff, even after leaving study. The server never lowers a stored priority (it checks and writes in one atomic update), so late or retried saves, simultaneous saves, and two tabs studying the same deck all merge correctly.

## Study Events

Each saved batch also produces a `StudyProgressSaved` event (cards reviewed and flagged, grouped by study session, plus the deck's name at the time so consumers never need to ask the deck service), published to the RabbitMQ fanout exchange `study.events`. Each consuming service binds its own queue to it.

The event is written to an outbox table in the same database transaction as the priorities, and a background relay sends waiting events to RabbitMQ every two seconds, deleting each once the broker confirms it. If RabbitMQ is down, saving and studying are unaffected: events wait in the outbox and are sent when it is back. Delivery is at-least-once, so consumers skip events whose `eventId` they have already processed.

Events are not stored for replay: a consumer receives events from the moment its queue first exists.

The **Review Insights** service consumes these events from its own durable queue (`review-insights.study-progress`) and stores one row per batch in its own `insights` schema, skipping any event it has already stored. `GET /api/insights/sessions` returns the logged-in user's recent study sessions (each session's batches added up, with its flag rate). A message that can never be processed (malformed, or refused by the database) is moved at once to a dead-letter queue (`review-insights.study-progress.dlq`) rather than retried. A message that couldn't be stored because the database was unreachable is retried with growing waits for about a minute, then put back on the queue for another round, so a valid event is never lost to an outage.

The **Analytics** service consumes the same events from its own queue (`analytics.study-progress`), independently of Review Insights, and uses them differently: it keeps only anonymous, system-wide totals per hour (cards reviewed, cards flagged, study saves), from which daily activity and peak hours are derived. It stores no user ids: it checks that each event is valid but reads only its counts and time, and to skip duplicates it keeps a keyed hash (HMAC, with a secret only Analytics holds) of each event id rather than the id itself, which begins with the user id. Without that secret its records can't be linked back to the users in other services' data. Recording an event and adding it to its hour happen in one transaction, so each event is counted exactly once. Failures are handled as in Review Insights, and both services accept and reject exactly the same events. `GET /api/analytics/summary` returns the all-time totals and the last 7 days by hour; it needs no login, since it contains nothing about any user (a real app would restrict the dashboard to administrators).

## How Deck Generation Works

In Study Mode, the user picks a topic from a fixed list and the deck service asks Google Gemini for 15 flashcards on it, requesting JSON in an exact shape. Only the chosen topic is sent. Every response is checked before use: exactly 15 cards, each with a non-blank question and answer within the 255-character limit, and no repeated questions; anything else counts as a failed attempt.

The user waits at most 30 seconds in all: a failed attempt is retried up to twice (after 1 and 2 seconds, plus a little randomness) when trying again could help, and never when it couldn't. At most three generations run at once, so a slow AI provider can't tie up the deck service. Once the cards pass the checks, they are saved as a new deck for the user, named "(generated)" and fully editable, and the user goes straight into studying it. Without a `GEMINI_API_KEY` the app runs normally and generation reports itself unavailable.
