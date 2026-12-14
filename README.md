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

## Security (Keycloak + JWT)
Every API call needs a Keycloak access token: `Authorization: Bearer <token>`. The gateway, order-service and
inventory-service each validate it (signature, expiry, issuer `http://localhost:8180/realms/fulfillment`, audience `thebasket-api`).
Anything not explicitly allowed is denied.

| Who | Roles | May call |
|---|---|---|
| customer1, customer2 (`<name>pass`) | CUSTOMER | `/api/orders/**` (own orders only), `GET /api/inventory/**` |
| warehouse1, operations1 (`<name>pass`) | WAREHOUSE / OPERATIONS | `GET /api/inventory/**`, `POST /api/inventory/{sku}/replenishments` |
| order-service client (service account) | ORDER_SERVICE | `/internal/**` on inventory-service only |

- The customer id is the token's `sub` claim. The old `X-Customer-Id` header is gone and ignored.
- `/internal/**` is never reachable through the gateway (403) and needs the ORDER_SERVICE role on inventory-service.
- Order-service gets its own token (client credentials) to call inventory; secret via `ORDER_SERVICE_CLIENT_SECRET`
  (local default in `application.yml`, development only).
- Get a token: `POST http://localhost:8180/realms/fulfillment/protocol/openid-connect/token` with
  `grant_type=password`, `client_id=thebasket-postman`, `username`, `password`.
- `keycloak/fulfillment-realm.json` is imported only when the realm does not exist yet. After editing it run
  `docker compose up -d --force-recreate keycloak`.

### Test
- Unit and integration tests: `./mvnw test` (JDK 25, Docker running).
- Live check against the running stack: `powershell -File scripts\test-security.ps1`
- Postman: import `postman/TheBasket-Demo.postman_collection.json` and run the collection. It logs in by itself.
  Before a re-run: `powershell -File scripts\reset-demo.ps1`.

## Pending
- Flyway migrations in each service under `src/main/resources/db/migration`
- Real secrets / HTTPS for any non-local environment, reconciliation, circuit breaker
