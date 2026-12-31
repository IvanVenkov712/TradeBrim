# TradeBrim frontend

The React and TypeScript app supports registration and sign-in, virtual cash and positions, quote browsing and order entry, and order history with execution details.

## Run locally

Use Node.js 24 to match the Docker build. Start the backend and gateway using the [deployment guide](../docs/deployment.md), then run these commands from `frontend/`.

~~~sh
npm ci
npm run dev
~~~

Open `http://localhost:5173` or the URL Vite prints. [Vite](vite.config.ts) proxies `/api` and WebSocket upgrades at `/ws` to localhost port 8080. In Compose, [Nginx](nginx.conf) forwards both to `gateway:8080` and serves the app on host port 3000 by default.

When using Vite with the Compose backend, set `APP_ALLOWED_ORIGINS` on `realtime-service` to `http://localhost:5173` in a Compose override and recreate that service. Use the exact origin Vite prints if the port changes. The [Realtime guide](../backend/realtime/README.md#run-locally) lists the separate development and Compose defaults.

## Session and updates

The browser saves the username, access token and expiry in local storage when available. Reloading restores a valid session. Signing out, token expiry or a protected HTTP 401 clears the active session. The order ticket remembers the portfolio and share quantity. Unconfirmed submissions use session storage in the current tab.

**Trade** loads a quote snapshot, then subscribes to prices for the listed assets. It requests a fresh snapshot every minute while connected with quotes and every five seconds otherwise. Private [STOMP notifications](../backend/realtime/README.md#event-routing) trigger fresh reads for orders, fills and portfolios. Pending orders fall back to polling when disconnected.

## Checks

~~~sh
npm run lint
npm run build
~~~

For a browser check, register, sign in, create a portfolio with virtual cash, and place a small market buy for a symbol shown under **Trade**. Check **Orders** for the execution and refresh the portfolio to verify the settled balance and holdings. If submission is unconfirmed, use **Retry same order** to reuse the original request key. Reload while signed in to check session restoration, then sign out and verify that a protected route takes you to sign-in.

See the [gateway routes](../backend/gateway/docs/ROUTING.md) for API paths and [Design](DESIGN.md) for UI conventions.
