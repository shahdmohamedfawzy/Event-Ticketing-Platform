# 🎟️ Zodiac — Event Ticketing Platform

A distributed, event-driven event-ticketing system built as a microservices architecture: independent Spring Boot services, each owning its own database and choosing the datastore that fits its access pattern, coordinated through an API gateway, a shared contracts library, and a RabbitMQ-based saga for cross-service transactions.

<p>
  <img alt="Java" src="https://img.shields.io/badge/Java-25-red?logo=openjdk&logoColor=white">
  <img alt="Spring Boot" src="https://img.shields.io/badge/Spring%20Boot-4.0-brightgreen?logo=springboot&logoColor=white">
  <img alt="Spring Cloud" src="https://img.shields.io/badge/Spring%20Cloud-2025.1-brightgreen?logo=spring&logoColor=white">
  <img alt="Maven" src="https://img.shields.io/badge/Maven-multi--module-C71A36?logo=apachemaven&logoColor=white">
  <img alt="Docker" src="https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white">
  <img alt="Kubernetes" src="https://img.shields.io/badge/Kubernetes-manifests-326CE5?logo=kubernetes&logoColor=white">
  <img alt="RabbitMQ" src="https://img.shields.io/badge/RabbitMQ-events-FF6600?logo=rabbitmq&logoColor=white">
  <img alt="PostgreSQL" src="https://img.shields.io/badge/PostgreSQL-per--service-4169E1?logo=postgresql&logoColor=white">
  <img alt="MongoDB" src="https://img.shields.io/badge/MongoDB-audit%20log-47A248?logo=mongodb&logoColor=white">
  <img alt="Redis" src="https://img.shields.io/badge/Redis-cache-DC382D?logo=redis&logoColor=white">
  <img alt="Elasticsearch" src="https://img.shields.io/badge/Elasticsearch-search-005571?logo=elasticsearch&logoColor=white">
  <img alt="Neo4j" src="https://img.shields.io/badge/Neo4j-graph-008CC1?logo=neo4j&logoColor=white">
  <img alt="Cassandra" src="https://img.shields.io/badge/Cassandra-scan%20events-1287B1?logo=apachecassandra&logoColor=white">
</p>

---

## What it does

Zodiac lets attendees discover events, book sessions, pay for them, receive tickets, and get scanned in at the door — and gives organizers the reporting, ratings, and analytics to run those events. That single user story is deliberately split across five services, each responsible for one bounded context, talking to each other over synchronous REST (Feign) for reads and an asynchronous event bus (RabbitMQ) for the multi-step booking-completion transaction.

The project's purpose was to build a *real* microservices system, not a simulated one: every service is independently deployable, owns its own PostgreSQL database, and is polyglot-persisted with whichever secondary datastore actually suits what it stores — search goes to Elasticsearch, a recommendation graph goes to Neo4j, high-volume scan telemetry goes to Cassandra.

## Highlights

- **Six independently deployable services** (5 domain services + API gateway) behind a single public entry point, coordinated over synchronous Feign calls and an asynchronous RabbitMQ event bus
- **True database-per-service** — five isolated PostgreSQL instances with no shared schema, migrated off a single shared database as the system matured
- **Polyglot persistence chosen for fit, not novelty** — Elasticsearch for full-text search, Neo4j for graph-based recommendations, Cassandra for high-volume time-series scan events
- **Choreographed saga** across booking, payment, ticketing, and user services for booking completion, with idempotent consumers and dead-letter queues on every listener
- **Defense-in-depth JWT authentication** — validated once at the gateway, then independently re-validated inside every service through a composable filter pipeline
- **Full observability stack** — Prometheus metrics, Grafana dashboards, Loki log aggregation, and correlation-ID tracing threaded through every HTTP hop and message
- **Two deployment targets** — Docker Compose for local development, a complete Kubernetes manifest set (Deployments, StatefulSets, ConfigMaps/Secrets, PVCs, a dedicated monitoring namespace) for cluster deployment

## Table of contents

- [Architecture](#architecture)
- [Services](#services)
- [Why five different databases](#why-five-different-databases)
- [The booking-completion saga](#the-booking-completion-saga)
- [Authentication & authorization](#authentication--authorization)
- [Design patterns](#design-patterns)
- [Tech stack](#tech-stack)
- [Observability](#observability)
- [Running it locally](#running-it-locally)
- [Deploying to Kubernetes](#deploying-to-kubernetes)
- [Project structure](#project-structure)
- [Testing](#testing)
- [License](#license)

---

## Architecture

```mermaid
flowchart TB
    client(["Client<br/>(web / mobile / Postman)"])

    subgraph edge[" "]
        gateway["API Gateway :8080<br/>Spring Cloud Gateway · JWT validation · routing"]
    end

    client -->|HTTPS| gateway

    gateway -->|/api/users/**| user["user-service :8081"]
    gateway -->|/api/events/**| event["event-service :8082"]
    gateway -->|/api/bookings/**| booking["booking-service :8083<br/>saga orchestrator"]
    gateway -->|/api/tickets/**| ticket["ticket-service :8084"]
    gateway -->|/api/sales/**| sales["sales-service :8085"]

    user --- userdb[(PostgreSQL<br/>etdb-users)]
    event --- eventdb[(PostgreSQL<br/>etdb-events)]
    event -.-> es[(Elasticsearch<br/>full-text search)]
    booking --- bookingdb[(PostgreSQL<br/>etdb-bookings)]
    booking -.-> neo4j[(Neo4j<br/>attendance graph)]
    ticket --- ticketdb[(PostgreSQL<br/>etdb-tickets)]
    ticket -.-> cass[(Cassandra<br/>scan events)]
    sales --- salesdb[(PostgreSQL<br/>etdb-sales)]

    user -.->|publish / consume| bus{{"RabbitMQ<br/>saga event bus"}}
    event -.->|publish / consume| bus
    booking -.->|publish / consume| bus
    ticket -.->|publish / consume| bus
    sales -.->|publish / consume| bus

    user -.->|audit / cache| shared[("MongoDB + Redis<br/>shared by all services")]
    event -.-> shared
    booking -.-> shared
    ticket -.-> shared
    sales -.-> shared
```

Every service also talks to its peers directly and synchronously through **Feign clients** defined once in the shared `contracts` module (e.g. `booking-service` reads event capacity from `event-service`, `sales-service` reads booking items from `booking-service`) — omitted above to keep the diagram readable, since the pattern is identical for all five.

## Services

| Service | Port | Responsibility | Database | Specialty store |
|---|---|---|---|---|
| **api-gateway** | `8080` | Single public entry point, JWT validation, path-based routing | — | — |
| **user-service** | `8081` | Accounts, auth, roles, favorite venues, activity feed | PostgreSQL | — |
| **event-service** | `8082` | Event & session catalog, full-text search, ratings, dashboards | PostgreSQL | Elasticsearch |
| **booking-service** | `8083` | Booking lifecycle, cost estimation, attendance graph, saga orchestration | PostgreSQL | Neo4j |
| **ticket-service** | `8084` | Ticket issuance, gate scanning, attendance analytics | PostgreSQL | Cassandra |
| **sales-service** | `8085` | Payment processing, refunds, promotions, revenue reporting | PostgreSQL | — |
| **contracts** | — | Shared Feign interfaces, DTOs, RabbitMQ event records, JWT config | — | — |

Every service shares **MongoDB** (a uniform audit/observer trail) and **Redis** (response caching) in addition to its own database.

## Why five different databases

This is the project's central architectural decision: rather than one shared schema, each service was migrated to its **own PostgreSQL instance**, and three services were given a second, specialty datastore chosen for what they actually do with their data:

- **event-service → Elasticsearch** — free-text search across name, description, and venue, filterable by category, date range, and rating, with the index kept in sync on every create/update/delete.
- **booking-service → Neo4j** — attendance is modeled as a graph (`User -[:ATTENDED]-> Event`), which turns "recommend events like the ones this person already went to" into a two-hop Cypher traversal instead of a brittle SQL self-join.
- **ticket-service → Cassandra** — gate-scan events are high-volume, append-only, and always queried by ticket ID with a time ordering — exactly Cassandra's sweet spot (partition key = ticket, clustering key = scan timestamp).

## The booking-completion saga

Completing a booking touches five services in sequence, coordinated asynchronously over RabbitMQ topic exchanges rather than a distributed transaction:

```mermaid
sequenceDiagram
    participant B as booking-service
    participant Q as RabbitMQ
    participant S as sales-service
    participant T as ticket-service
    participant U as user-service

    B->>Q: booking.completed
    Q->>S: (consume)
    S->>S: create PENDING sale
    S->>Q: payment.initiated
    Q->>B: (consume) → status = PAYMENT_PENDING
    Note over S: client pays via sales-service
    S->>Q: payment.completed
    Q->>B: (consume) → status = PAID
    Q->>T: (consume, audit)
    Q->>U: (consume) → totalSpent += amount
```

Each consumer is idempotent (a processed-event ledger keyed by event ID), and every queue is backed by a dead-letter exchange with a bounded retry policy — a failed or malformed message doesn't loop forever, it lands in a DLQ for inspection.

## Authentication & authorization

Authentication is JWT-based and centralized. `user-service` issues signed tokens on register/login, hashing passwords with BCrypt. The **API gateway** validates every incoming request's token before it's allowed to reach a service and forwards the caller's identity downstream as `X-User-Id` / `X-User-Role` / `X-User-Email` headers plus an `X-Correlation-ID` for tracing. Each service then **independently re-validates** the token through its own request pipeline — a Chain-of-Responsibility filter (token extraction → signature validation → user loading → role authorization) — so no service implicitly trusts the gateway alone. A shared `JwtConfigurationManager` in the `contracts` module keeps signing configuration consistent across every JVM.

## Design patterns

The system leans on classic GoF patterns as real architectural tools, not textbook exercises:

| Pattern | Where | Why |
|---|---|---|
| **Chain of Responsibility** | JWT authentication pipeline in every service (`TokenExtraction → SignatureValidation → UserLoader → RoleAuthorization`) | Each concern (token presence, signature, user identity, role) is independently testable and composable |
| **Observer** | Domain audit logging (`EntityObserver` → `MongoEventLogger`) fires on every create/update/delete across all five services | Decouples "a booking was created" from "log it to Mongo" — new listeners can subscribe without touching business logic |
| **Strategy** | Refund calculation in sales-service (`FullWindowRefundStrategy` / `PartialWindowRefundStrategy` / `NoRefundStrategy`, chosen by time-to-event) | Refund policy varies by a clean, swappable rule rather than a branching `if` chain |
| **Adapter** | Translating Cassandra rows, Elasticsearch hits, and JDBC object arrays into typed DTOs | Keeps persistence-shape details out of the service layer |
| **Builder** | DTO construction across every service's `dto` package | Readable, immutable construction for multi-field response objects |
| **Singleton** | `JwtConfigurationManager` in the shared `contracts` module | One source of truth for JWT signing configuration, reused by every service |
| **Factory** | `EventFactory` for constructing the correct audit-event type per domain action | Centralizes event-type-to-class mapping for the Observer pipeline |
| **Saga (choreography)** | Booking-completion flow across booking/sales/ticket/user via RabbitMQ | Coordinates a multi-service transaction without a distributed lock or 2PC |

## Tech stack

**Language & build**
Java 25 · Maven (multi-module reactor) · Spring Boot 4.0 · Spring Cloud 2025.1

**Web & inter-service communication**
Spring MVC · Spring Cloud Gateway (WebFlux) · OpenFeign · JWT (`jjwt`) · Spring Security

**Data**
PostgreSQL 17 (one instance per service) · MongoDB · Redis · Elasticsearch 9 · Neo4j · Apache Cassandra

**Messaging**
RabbitMQ (topic exchanges, dead-letter queues, retry policies)

**Observability**
Micrometer · Prometheus · Grafana · Loki (structured logs, correlation-ID tracing across every hop)

**Testing**
JUnit 5 · Mockito · Spring Boot Test · Spring Security Test · REST Assured

**Containerization & deployment**
Docker · Docker Compose · Kubernetes (Deployments, StatefulSets, ConfigMaps, Secrets, PVCs, namespaced monitoring stack)

## Observability

Every request is tagged with a correlation ID at the API gateway and threaded through Feign headers and RabbitMQ message headers via MDC, so a single request can be traced end-to-end through logs across every service it touches. Each service exposes Prometheus metrics via Actuator (request rates, latency percentiles, JVM/HikariCP stats) and ships structured JSON logs to Loki; Grafana dashboards visualize both per service.

## Running it locally

**Prerequisites:** Docker & Docker Compose.

```bash
git clone <this-repo>
cd 23-Zodiac-EventTicketing
docker compose up --build
```

This brings up all five per-service PostgreSQL instances, the shared MongoDB/Redis/Elasticsearch/Neo4j/Cassandra/RabbitMQ stack, all five microservices, and the API gateway, wired together with health-check-gated startup ordering. All configuration (DB credentials, the JWT secret, inter-service Feign URLs) is environment-variable-driven with sane local defaults — nothing is hardcoded into the jars.

| Endpoint | Purpose |
|---|---|
| `http://localhost:8080` | API Gateway — the single entry point for all API traffic |
| `http://localhost:15672` | RabbitMQ management UI (`guest` / `guest`) |
| `http://localhost:7474` | Neo4j Browser (`neo4j` / `neo4jpass`) |
| `http://localhost:9200` | Elasticsearch |
| `localhost:5433`–`5437` | Per-service PostgreSQL instances (users, events, bookings, tickets, sales) |
| `localhost:27017` | MongoDB (shared audit log) |
| `localhost:6379` | Redis (shared cache) |
| `localhost:9042` | Cassandra (ticket scan events) |

Every route is served through the gateway (`/api/users/**`, `/api/events/**`, `/api/bookings/**`, `/api/tickets/**`, `/api/sales/**`); register via `POST /api/auth/register` and log in via `POST /api/auth/login` to get a bearer token for everything else.

## Deploying to Kubernetes

A full manifest set lives under [`k8s/`](k8s) — namespaces, per-service ConfigMaps and Secrets, Deployments for the stateless services, StatefulSets with `volumeClaimTemplates` for every datastore, and a self-contained `monitoring` namespace running Prometheus, Grafana, and Loki with provisioned dashboards.

```bash
kubectl apply -f k8s/namespaces/
kubectl apply -f k8s/secrets/ -f k8s/configmaps/
kubectl apply -f k8s/statefulsets/ -f k8s/services/ -f k8s/pvcs/
kubectl apply -f k8s/deployments/
kubectl apply -f k8s/monitoring/
```

## Project structure

| Path | Contents |
|---|---|
| [`contracts/`](contracts) | Shared Feign client interfaces, DTOs, RabbitMQ event records, JWT config |
| [`api-gateway/`](api-gateway) | Spring Cloud Gateway — single entry point, JWT filter, routing |
| [`user-service/`](user-service) | Accounts, auth, roles, favorite venues |
| [`event-service/`](event-service) | Event/session catalog, Elasticsearch search |
| [`booking-service/`](booking-service) | Booking lifecycle, Neo4j attendance graph, saga orchestration |
| [`ticket-service/`](ticket-service) | Ticket issuance, Cassandra scan events |
| [`sales-service/`](sales-service) | Payments, refunds, promotions |
| [`k8s/`](k8s) | Kubernetes manifests — namespaces through the monitoring stack |
| [`cassandra-init/`](cassandra-init) | Keyspace bootstrap for ticket-service |
| [`docker-compose.yaml`](docker-compose.yaml) | Full local stack |

Each service module follows the same internal layout: `controller/` → `service/` → `repository/` → `model/`, with `security/`, `messaging/`, `observer/`, and `config/` packages for the cross-cutting concerns described above.

## Testing

Each service ships JUnit 5 + Mockito unit tests around its core business logic (Feign error-handling branches, saga transition guards, attendance recording, caching behavior), plus Spring context-load smoke tests. Security-focused suites use `spring-security-test`; one integration suite in `event-service` uses REST Assured against a running stack for end-to-end request flows.

## License

Built as coursework for the Advanced Computer Lab (ACL) course — Milestone 3 covers the database-per-service migration, saga messaging, API gateway, and Kubernetes deployment. No formal open-source license is applied; shared here as a portfolio/reference project.
