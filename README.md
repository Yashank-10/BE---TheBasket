# TheBasket

TheBasket is a small order and inventory system with a React operations UI. The backend is split into an API gateway, an order service, an inventory service, and Eureka service discovery. PostgreSQL stores orders and stock separately. Creating an order asks Inventory to reserve stock; the order status records the outcome.

This README is an end-to-end explanation of the APIs, backend flow, and UI integration. The UI uses the existing API contracts; it does not add or change backend endpoints.

## Architecture at a glance

```mermaid
flowchart LR
    Browser["React + Vite UI<br/>localhost:5173"] -->|"public /api/**"| Gateway["API Gateway<br/>localhost:8080"]
    Gateway -->|"Eureka load-balanced route"| Orders["Order Service<br/>localhost:8081"]
    Gateway -->|"Eureka load-balanced route"| Inventory["Inventory Service<br/>localhost:8082"]
    Orders -->|"PUT /internal/reservations/{orderId}<br/>GET /internal/reservations/{orderId}"| Inventory
    Orders --> OrderDB[("PostgreSQL<br/>order_db")]
    Inventory --> InventoryDB[("PostgreSQL<br/>inventory_db")]
    Gateway -. registers / discovers .-> Eureka["Discovery Server<br/>localhost:8761"]
    Orders -. registers / discovers .-> Eureka
    Inventory -. registers / discovers .-> Eureka
    Browser -. "Vite dev proxy: internal routes go directly to Inventory" .-> Inventory
```

| Component | Local URL / port | Responsibility |
|---|---|---|
| React + Vite | `http://localhost:5173` | Orders, inventory, and reservation screens |
| API gateway | `http://localhost:8080` | Routes public order and inventory APIs |
| Order service | `http://localhost:8081` | Creates and reads customer orders; coordinates reservations |
| Inventory service | `http://localhost:8082` | Reads/replenishes stock and makes reservation decisions |
| Eureka | `http://localhost:8761` | Service registration and discovery |
| PostgreSQL | `localhost:5433` | Separate `order_db` and `inventory_db` databases |
| Keycloak container | `http://localhost:8180` | Available in local compose; not connected to API authentication |

The gateway exposes `/api/orders` and `/api/inventory/**`. It deliberately does not route `/internal/**`. The order service calls the inventory reservation API directly service-to-service. For the local UI's advanced reservation screen, Vite proxies `/internal/**` straight to port 8082; this is a development convenience, not a production security boundary.

## The seven REST APIs

All responses and field names below are the backend's actual JSON contracts. Timestamps are ISO-8601 UTC values. Unless noted otherwise, successful API bodies are JSON.

### Public APIs

| # | Method and URL | Required request | Successful response |
|---|---|---|---|
| 1 | `POST /api/orders` | `X-Customer-Id` header and the create-order JSON body below | `201 Created`, `OrderResponse`, and a `Location: /api/orders/{id}` header |
| 2 | `GET /api/orders/{id}` | `X-Customer-Id` header; `{id}` is an order UUID; no body | `200 OK`, one `OrderResponse` |
| 3 | `GET /api/orders?page=0&size=20` | `X-Customer-Id` header; zero-based `page` (default 0); `size` 1–100 (default 20); no body | `200 OK`, an `OrderPageResponse` |
| 4 | `GET /api/inventory/{sku}` | SKU path value; no body | `200 OK`, one `StockResponse` |
| 5 | `POST /api/inventory/{sku}/replenishments` | SKU path value and the replenishment JSON body below | `200 OK`, updated `StockResponse` |

Public API base URL: `http://localhost:8080`. For local service-level debugging, APIs 1–3 can be called directly on port 8081 and APIs 4–5 directly on port 8082.

**Create order request** (`POST /api/orders`):

```http
X-Customer-Id: customer-123
Content-Type: application/json
```

```json
{
  "sku": "KB-100",
  "quantity": 2
}
```

`X-Customer-Id` is required, trimmed by the service, and must be 1–100 characters. `sku` is required, 1–50 characters, and uses uppercase letters, digits, or hyphens. `quantity` is required and must be an integer from 1 to 20.

**Order response** (`OrderResponse`):

```json
{
  "id": "8ea48995-25e8-47d2-a14c-8716a8c94fe5",
  "sku": "KB-100",
  "quantity": 2,
  "status": "CONFIRMED",
  "createdAt": "2026-12-13T09:30:00Z"
}
```

The response does not return `customerId`. The order status is one of `PENDING_RESERVATION`, `CONFIRMED`, or `REJECTED`. A `201` means the order record was created; its reservation outcome is represented by `status`.

**List response** (`GET /api/orders`):

```json
{
  "content": [
    {
      "id": "8ea48995-25e8-47d2-a14c-8716a8c94fe5",
      "sku": "KB-100",
      "quantity": 2,
      "status": "CONFIRMED",
      "createdAt": "2026-12-13T09:30:00Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

Orders are filtered by `X-Customer-Id`, sorted newest first, and paginated.

**Stock response** (`GET /api/inventory/{sku}` and the replenishment response):

```json
{
  "sku": "KB-100",
  "quantity": 5,
  "updatedAt": "2026-12-13T09:30:00Z"
}
```

There is no product catalog, product name/price, or list-all-stock endpoint. Inventory uses SKU as the stock record's ID. The UI only displays SKUs it has successfully looked up; it does not invent products.

**Replenish request** (`POST /api/inventory/{sku}/replenishments`):

```json
{
  "quantity": 10
}
```

Quantity must be an integer from 1 to 10,000. Replenishment adds units to an **existing** SKU; it does not create one.

### Internal reservation APIs

These are called by Order Service and exposed only directly by Inventory Service—not by the API gateway.

| # | Method and URL | Required request | Successful response |
|---|---|---|---|
| 6 | `PUT /internal/reservations/{orderId}` | `{orderId}` UUID and the reservation JSON below | `200 OK`, one `ReservationResponse` |
| 7 | `GET /internal/reservations/{orderId}` | `{orderId}` UUID; no body | `200 OK`, the saved `ReservationResponse` |

**Reservation request**:

```json
{
  "sku": "KB-100",
  "quantity": 2
}
```

The SKU rules match order creation; quantity is an integer from 1 to 20.

**Reservation response**:

```json
{
  "orderId": "8ea48995-25e8-47d2-a14c-8716a8c94fe5",
  "sku": "KB-100",
  "quantity": 2,
  "status": "RESERVED",
  "createdAt": "2026-12-13T09:30:00Z"
}
```

Reservation `status` is `RESERVED` or `UNAVAILABLE`. A `RESERVED` decision deducts stock; an `UNAVAILABLE` decision leaves stock unchanged. The decision is stored by `orderId`. Repeating the same ID with the same SKU and quantity returns the same saved result without deducting stock again. Reusing the ID with different details returns `409 IDEMPOTENCY_CONFLICT`.

### Errors and validation

Both services use this general error body:

```json
{
  "timestamp": "2026-12-13T09:40:00Z",
  "status": 404,
  "code": "SKU_NOT_FOUND",
  "message": "SKU not found: UNKNOWN-1",
  "path": "/api/inventory/UNKNOWN-1",
  "correlationId": "b605ac12-a137-4e8d-92ab-a72e81d5f064"
}
```

Common outcomes include `400` for invalid input or missing order headers, `404 ORDER_NOT_FOUND` for an order absent from the caller's customer scope, `404 SKU_NOT_FOUND` for unknown inventory, `404 RESERVATION_NOT_FOUND` for a missing reservation, and `409 IDEMPOTENCY_CONFLICT` when a reservation ID is reused with different details. Error `message` and `correlationId` are request-specific.

## How an order moves through the backend

```mermaid
sequenceDiagram
    actor User
    participant UI as React UI
    participant Gateway as API Gateway
    participant Order as Order Service
    participant OrderDB as Order PostgreSQL
    participant Inventory as Inventory Service
    participant InventoryDB as Inventory PostgreSQL

    User->>UI: Submit SKU, quantity, customer ID
    UI->>Gateway: POST /api/orders + X-Customer-Id
    Gateway->>Order: Route /api/orders
    Order->>OrderDB: Save PENDING_RESERVATION order + initial history
    Order-->>Order: Commit order before external call
    Order->>Inventory: PUT /internal/reservations/{orderId}
    Inventory->>InventoryDB: Lock SKU stock row
    Inventory->>InventoryDB: Reuse saved decision or deduct if enough stock
    Inventory->>InventoryDB: Save reservation decision in same transaction
    Inventory-->>Order: RESERVED, UNAVAILABLE, or an error/outcome
    Order->>OrderDB: CONFIRMED or REJECTED + status history when decisive
    Order-->>Gateway: 201 + current OrderResponse
    Gateway-->>UI: OrderResponse
    UI->>Gateway: Refresh orders and GET /api/inventory/{sku}
```

1. The controller validates `X-Customer-Id`, SKU, and quantity.
2. Order Service writes the new order as `PENDING_RESERVATION` and records its initial status history in the order database. It commits before making the network call so a slow Inventory response does not roll back or lose the order.
3. Order Service sends the new order UUID, SKU, and quantity to Inventory's `PUT /internal/reservations/{orderId}`.
4. Inventory locks the SKU row so competing reservations/replenishments cannot make a decision against the same stale quantity. It checks for a prior decision for this order ID. If this is a new request and enough stock exists, it subtracts the quantity; otherwise it records `UNAVAILABLE` without subtracting. It saves the stock change and reservation decision together in one transaction.
5. A clear `RESERVED` result makes the order `CONFIRMED`; `UNAVAILABLE` or unknown SKU makes it `REJECTED`. The transition and its status-history entry are written transactionally. A decided order does not transition again.
6. If the result is unclear—for example, Inventory times out—the order remains `PENDING_RESERVATION`. It is still returned as a created order (`201`), rather than incorrectly claiming the stock was reserved or rejecting the order.

### Retry and pending-order recovery

The order service's HTTP client has a 1-second connection timeout, a 3-second response timeout, up to 3 attempts for connection-refused errors, and a 200 ms delay between those retries. A timeout or other unclear answer is treated as unknown, not as proof that no reservation happened. The inventory reservation's idempotency key is the order UUID, which makes retrying a request with the same order details safe.

The recovery scheduler is enabled by default. Every 15 seconds it checks up to 50 `PENDING_RESERVATION` orders that have been pending for at least 30 seconds. For each, it asks Inventory for the saved reservation. If Inventory has no decision for that order ID, it re-sends the reservation request; the same idempotency behavior prevents a duplicate stock deduction if Inventory had already committed the first request. A recovered result then goes through the same status transition/history logic as the normal request.

`SLOW-100` is seeded for local demonstration and delays a reservation response by 8 seconds, longer than the order client's 3-second read timeout. This can demonstrate a temporarily pending order and later recovery. It is not a separate API behavior.

## How the UI and backend are integrated

The UI lives in `frontend/` and is a React SPA built with Vite. `frontend/vite.config.js` sets up these development proxies:

| Browser request | Vite proxy target | Why |
|---|---|---|
| `/api/orders/**` | `http://localhost:8080` (gateway) | Public order APIs route through the gateway |
| `/api/inventory/**` | `http://localhost:8080` (gateway) | Public stock APIs route through the gateway |
| `/internal/reservations/**` | `http://localhost:8082` (inventory service) | Gateway intentionally does not expose internal routes |

The frontend API helper sends JSON bodies with `Content-Type: application/json`, attaches the active `X-Customer-Id` to order requests, parses JSON responses, and surfaces backend error messages/status codes. Form validation mirrors the backend constraints to prevent common invalid submissions; the backend remains authoritative.

The customer ID in the top bar is stored in browser local storage and sent as a header—it is not a login token. There is no authentication or authorization configuration in the backend. The backend currently scopes orders by that caller-supplied ID only. This UI and its internal-route proxy are intended for a trusted local development environment.

The app has four main screens:

| Screen | APIs used | What happens |
|---|---|---|
| **Orders** | `GET /api/orders`, `GET /api/orders/{id}` | Lists the active customer's orders, pages through results, and fetches a selected order's detail using the required customer header. |
| **New order** | `GET /api/inventory/{sku}`, `POST /api/orders` | Optionally checks live stock, validates SKU and quantity, submits one order request, then refreshes the orders and stock views. It does **not** call the manual reservation API: the backend already reserves stock as part of order creation. |
| **Inventory** | `GET /api/inventory/{sku}`, `POST /api/inventory/{sku}/replenishments` | Looks up SKUs from real backend responses and replenishes existing stock. The loaded rows are shared app state; after successful order/replenishment/reservation activity, relevant stock/order data is refreshed. |
| **Reservations** | `PUT /internal/reservations/{orderId}`, `GET /internal/reservations/{orderId}` | Advanced service-level lookup and manual reservation tools. The UI warns that `PUT` can deduct stock without creating an order; a retry must reuse the same order ID and matching SKU/quantity. |

There is no fake catalog or fabricated stock in the UI. The local database seeds `KB-100` and `SLOW-100` with an initial quantity of 5 each; current quantity may differ after earlier requests. Since the backend has no list-all-stock or create-SKU API, the Inventory screen shows only SKUs actually looked up and returned by Inventory.

## Explain it as a demo

1. Start on **Inventory**, look up `KB-100`, and note the live quantity returned by `GET /api/inventory/KB-100`.
2. Go to **New order**, enter a customer ID in the top bar, use SKU `KB-100` and a quantity of `1`, then submit. Explain that the browser sends `POST /api/orders` only; the Order Service—not the browser—calls Inventory to reserve the stock.
3. Point out the returned order UUID and status. `CONFIRMED` means Inventory returned `RESERVED`; `REJECTED` represents insufficient stock or an unknown SKU. A temporarily `PENDING_RESERVATION` order means the network result was unclear and the backend recovery process will reconcile it.
4. Open **Orders** and select the new row. The UI calls the customer-scoped list and detail APIs. Return to **Inventory** and look up `KB-100` again to see the updated quantity.
5. Use **Add stock** to call replenishment and explain it only applies to an existing SKU. This should increase the displayed live quantity.
6. If demonstrating the **Reservations** screen, use an existing order UUID with the same SKU and quantity as that order. Explain idempotency and the warning: this is a direct internal service operation, not a second step in normal checkout.

## Run locally

### Prerequisites

- JDK 25
- Docker Desktop
- Node.js and npm
- IntelliJ IDEA (or another Maven-capable IDE)

### Start

1. From the repository root, start PostgreSQL and Keycloak containers:

   ```sh
   docker compose up -d
   ```

2. Open the root `pom.xml` as a Maven project in IntelliJ.
3. Start the backend applications in this order: discovery-server, inventory-service, order-service, then api-gateway. Local ports are listed in the architecture table above.
4. In a separate terminal, install and start the frontend:

   ```sh
   cd frontend
   npm install
   npm run dev
   ```

5. Open `http://localhost:5173`.

Readiness endpoints are available at `http://localhost:<port>/actuator/health/readiness`. The Eureka dashboard is at `http://localhost:8761`. The Postman examples are in [`postman/postman-guide.md`](postman/postman-guide.md).

### Stop

Stop the containers but keep database data:

```sh
docker compose stop
```

`docker compose down -v` removes the containers and database volume, deleting stored data.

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
