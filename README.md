# The Basket - Backend

Setup skeleton only. Business APIs, security and resilience are not implemented yet.

## Prerequisites
- JDK 25
- Docker Desktop
- IntelliJ IDEA (or any Maven capable IDE)

## Modules
| Module | Port |
|---|---|
| api-gateway | 8080 |
| order-service | 8081 |
| inventory-service | 8082 |
| discovery-server | 8761 |
| Keycloak (Docker) | 8180 |
| PostgreSQL (Docker) | 5433 |

## Run
1. From the repository root: `docker compose up -d`
2. In IntelliJ, add `pom.xml` as a Maven project.
3. Start in this order: discovery-server, inventory-service, order-service, api-gateway.

## Check
- Eureka dashboard: http://localhost:8761
- Readiness: `http://localhost:<port>/actuator/health/readiness`

## Stop
`docker compose stop` keeps data. `docker compose down -v` deletes the database.

## Pending
- Flyway migrations in each service under `src/main/resources/db/migration`
- Supplied Keycloak realm JSON in `keycloak/` (do not commit real secrets)
- JWT security, APIs, reconciliation, circuit breaker, tests
