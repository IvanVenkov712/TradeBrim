# TradeBrim frontend

The React and TypeScript app supports registration and sign-in, virtual cash and positions, quote browsing and order entry, and order history with execution details.

## Run locally

Use Node.js 24 to match the Docker build. Start the backend and gateway using the [deployment guide](../docs/deployment.md), then run these commands from `frontend/`.

~~~sh
npm ci
npm run dev
~~~

Open `http://localhost:5173` or the URL Vite prints. The [Vite proxy](vite.config.ts) forwards relative `/api` requests to the gateway on `http://localhost:8080`. In Compose, [Nginx](nginx.conf) forwards the same paths to `gateway:8080` and serves the SPA on host port 3000 by default.

## Checks

~~~sh
npm run lint
npm run build
~~~

For a browser check, register, sign in, create a portfolio with virtual cash, and place a small market buy for a symbol shown under **Trade**. Check **Orders** for the execution and refresh the portfolio to verify the settled balance and holdings. If submission is unconfirmed, use **Retry same order** to reuse the original request key. Refreshing the browser requires signing in again.

See the [gateway routes](../backend/gateway/docs/ROUTING.md) for API paths and [Design](DESIGN.md) for UI conventions.
