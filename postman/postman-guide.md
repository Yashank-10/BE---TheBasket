# The Basket API Postman Guide

This guide covers the order and inventory APIs, including the inventory reservation endpoints used internally by the order service.

## 1. Start the services

From the repository root, start the local dependencies:

```bash
docker compose up -d
```

Start the services in this order: discovery-server, inventory-service, order-service, then api-gateway. Local base URLs:

| Variable | URL | Use |
|---|---|---|
| `gatewayUrl` | `http://localhost:8080` | Public API routes |
| `orderServiceUrl` | `http://localhost:8081` | Direct order-service requests |
| `inventoryServiceUrl` | `http://localhost:8082` | Inventory APIs, including internal reservations |

The gateway routes `/api/orders` and `/api/inventory/**`. It deliberately does not route `/internal/**`; call reservation endpoints directly on `inventoryServiceUrl`.

In Postman, create an environment with these suggested variables:

| Variable | Example |
|---|---|
| `gatewayUrl` | `http://localhost:8080` |
| `orderServiceUrl` | `http://localhost:8081` |
| `inventoryServiceUrl` | `http://localhost:8082` |
| `customerId` | `customer-123` |
| `sku` | `KB-100` |
| `orderId` | `00000000-0000-0000-0000-000000000001` |

The seeded inventory includes `KB-100` and `SLOW-100`, each initially with quantity `5`. `SLOW-100` intentionally has a delayed reservation response in the local demo.

## 2. Orders

All order endpoints require the `X-Customer-Id` header. The value must be non-empty and no longer than 100 characters. Orders are scoped to this customer: a customer cannot fetch another customer's order.

### Create an order

**`POST {{gatewayUrl}}/api/orders`**  
Also available directly at `{{orderServiceUrl}}/api/orders`.

Headers:

```text
Content-Type: application/json
X-Customer-Id: {{customerId}}
```

Request body:

```json
{
  "sku": "{{sku}}",
  "quantity": 2
}
```

`sku` is required, at most 50 characters, and may contain uppercase letters, digits, and hyphens only. `quantity` is required and must be an integer from 1 to 20.

**Success: `201 Created`**. The response includes the current reservation result when available. `status` may be `CONFIRMED`, `REJECTED`, or `PENDING_RESERVATION`.

```json
{
  "id": "8ea48995-25e8-47d2-a14c-8716a8c94fe5",
  "sku": "KB-100",
  "quantity": 2,
  "status": "CONFIRMED",
  "createdAt": "2026-12-13T09:30:00Z"
}
```

The response includes a `Location` header pointing to `/api/orders/{id}`. `SLOW-100` delays the inventory reply long enough that a newly created order may initially remain `PENDING_RESERVATION`; the service retries/reconciles the reservation asynchronously.

### Get an order

**`GET {{gatewayUrl}}/api/orders/{{orderId}}`**  
Also available directly at `{{orderServiceUrl}}/api/orders/{{orderId}}`.

Headers:

```text
X-Customer-Id: {{customerId}}
```

No request body.

**Success: `200 OK`**

```json
{
  "id": "8ea48995-25e8-47d2-a14c-8716a8c94fe5",
  "sku": "KB-100",
  "quantity": 2,
  "status": "CONFIRMED",
  "createdAt": "2026-12-13T09:30:00Z"
}
```

### List the current customer's orders

**`GET {{gatewayUrl}}/api/orders?page=0&size=20`**  
Also available directly at `{{orderServiceUrl}}/api/orders?page=0&size=20`.

Headers:

```text
X-Customer-Id: {{customerId}}
```

No request body. `page` is zero-based and defaults to `0`. `size` defaults to `20` and must be from 1 to 100. Results are ordered newest first.

**Success: `200 OK`**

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

## 3. Inventory

### Get stock for a SKU

**`GET {{gatewayUrl}}/api/inventory/{{sku}}`**  
Also available directly at `{{inventoryServiceUrl}}/api/inventory/{{sku}}`.

No request body.

**Success: `200 OK`**

```json
{
  "sku": "KB-100",
  "quantity": 5,
  "updatedAt": "2026-12-13T09:30:00Z"
}
```

### Replenish an existing SKU

**`POST {{gatewayUrl}}/api/inventory/{{sku}}/replenishments`**  
Also available directly at `{{inventoryServiceUrl}}/api/inventory/{{sku}}/replenishments`.

Headers:

```text
Content-Type: application/json
```

Request body:

```json
{
  "quantity": 10
}
```

`quantity` is required and must be an integer from 1 to 10,000. Replenishment adds to an existing SKU; it does not create a new SKU.

**Success: `200 OK`**

```json
{
  "sku": "KB-100",
  "quantity": 15,
  "updatedAt": "2026-12-13T09:35:00Z"
}
```

## 4. Internal inventory reservations

These are service-to-service endpoints. They are **not exposed through the API gateway**. Use `{{inventoryServiceUrl}}` directly.

### Reserve stock for an order

**`PUT {{inventoryServiceUrl}}/internal/reservations/{{orderId}}`**

Headers:

```text
Content-Type: application/json
```

Request body:

```json
{
  "sku": "{{sku}}",
  "quantity": 2
}
```

`sku` is required, at most 50 characters, and may contain uppercase letters, digits, and hyphens only. `quantity` is required and must be an integer from 1 to 20.

**Success: `200 OK`**. `status` is `RESERVED` when stock was deducted, or `UNAVAILABLE` when the stock was insufficient. Repeating the same `orderId` and body returns the saved result without deducting stock again. Reusing an `orderId` with a different SKU or quantity returns `409 Conflict`.

```json
{
  "orderId": "8ea48995-25e8-47d2-a14c-8716a8c94fe5",
  "sku": "KB-100",
  "quantity": 2,
  "status": "RESERVED",
  "createdAt": "2026-12-13T09:30:00Z"
}
```

### Get a reservation

**`GET {{inventoryServiceUrl}}/internal/reservations/{{orderId}}`**

No request body.

**Success: `200 OK`**

```json
{
  "orderId": "8ea48995-25e8-47d2-a14c-8716a8c94fe5",
  "sku": "KB-100",
  "quantity": 2,
  "status": "RESERVED",
  "createdAt": "2026-12-13T09:30:00Z"
}
```

## 5. Error responses

Both services return JSON errors using this shape:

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

The `timestamp`, `message`, and `correlationId` values depend on the request. Common errors:

| API | HTTP status | Example `code` | When it occurs |
|---|---:|---|---|
| Orders | 400 | `MISSING_HEADER` | `X-Customer-Id` is absent |
| Orders | 400 | `INVALID_REQUEST` | Invalid customer ID, page, or size |
| Orders | 400 | `VALIDATION_ERROR` | Invalid order SKU or quantity |
| Orders | 400 | `MALFORMED_REQUEST` | Missing or invalid JSON body |
| Orders | 404 | `ORDER_NOT_FOUND` | Order does not exist or is not owned by this customer |
| Inventory | 400 | `VALIDATION_ERROR` | Invalid replenishment/reservation body or UUID |
| Inventory | 400 | `MALFORMED_REQUEST` | Missing or invalid JSON body |
| Inventory | 404 | `SKU_NOT_FOUND` | SKU does not exist |
| Inventory | 404 | `RESERVATION_NOT_FOUND` | No reservation exists for the order ID |
| Inventory reservation | 409 | `IDEMPOTENCY_CONFLICT` | An order ID was reused with different reservation details |

Validation errors and malformed request bodies use `400 Bad Request`. Check the returned `message` for the specific validation detail.
