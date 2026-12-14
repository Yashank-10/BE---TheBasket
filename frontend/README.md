# TheBasket frontend

React + Vite operations UI for the existing order and inventory services. No backend API behavior is changed.

## Run locally

1. Start Docker dependencies from the repository root with `docker compose up -d`.
2. Start the discovery server, inventory service, order service, and API gateway (in that order).
3. In this directory, run:

   ```sh
   npm install
   npm run dev
   ```

4. Open the Vite URL shown in the terminal (normally `http://localhost:5173`).

Vite proxies public `/api/**` calls to the gateway on port 8080. The internal `/internal/reservations/**` routes are intentionally not exposed by the gateway and are proxied directly to inventory-service on port 8082 for this local-only UI.

## API behavior and local data

- The Orders screen requires a customer ID in the top bar; it sends that value in `X-Customer-Id`.
- Inventory SKUs are loaded only by querying the backend. There is no catalog endpoint; the local database seeds `KB-100` and `SLOW-100`.
- Creating an order calls `POST /api/orders`, which already triggers inventory reservation. Do not separately call the manual reservation operation for a normal order.
- The Reservations screen includes an explicit warning because its manual `PUT` can deduct stock without creating an order.
- The backend currently has no authentication configuration. This UI is intended for local development and does not provide access control.
