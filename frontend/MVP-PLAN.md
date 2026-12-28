# TradeBrim frontend MVP plan

This document records the original frontend proposal. The current build includes gateway routes for market quotes and trades, a browser app served by Compose, and order rejection reasons. See the [frontend guide](README.md) for current setup and the [gateway route reference](../backend/gateway/docs/ROUTING.md) for current API access.

The first usable workflow is to sign in, create a simulated USD portfolio, submit a whole-share market order, follow its status, inspect the fill and revisit holdings. Use Portfolio as the landing page and Orders as the activity history. A separate dashboard and execution feed would duplicate these views.

This proposal follows [AGENTS.md](AGENTS.md), [DESIGN.md](DESIGN.md) and the [MVP scope](../README.md). For trading behavior, use the [implemented trading rules](../backend/docs/trading-rules.md). They resolve the README's open pricing question. Portfolio settles at the actual fill price even when this produces negative cash.

## Routes and page responsibilities

Use React Router in declarative mode with a public layout and one authenticated layout. Redirect `/` to `/portfolios` or `/login` according to session state. Return to the requested internal route after login. Give unknown routes a recovery link. Treat inaccessible records as unavailable and offer a return to the list.

| Route | Trader workflow | Existing gateway calls under `/api` |
| --- | --- | --- |
| `/register`, `/login` | Register with username, full name, email and password. On 201 show sign-in with username prefilled. Log in with username and password. | POST `/auth/register`, POST `/auth/login`, GET `/users/me` |
| `/portfolios` | Compare named portfolios by total, reserved and available USD cash. Show an inline creation form for the first portfolio and a Create action thereafter. | GET `/portfolios/all`, POST `/portfolios/create` with name and initialCash |
| `/portfolios/:portfolioId` | Show cash and holdings by asset and total shares. Link to Trade with this portfolio selected. A holding can prefill a sell ticket. | GET `/portfolios/{id}` and `/portfolios/{id}/positions` in parallel |
| `/trade` | Select a named portfolio, asset, buy or sell and positive whole shares. Review the exact intent and market price uncertainty before submitting. If no portfolios exist, link to creation. | Reuse portfolio list and selected holdings. POST `/orders/create` |
| `/orders` | Show newest orders first with creation time, asset, side, quantity, portfolio name and status. Filter by asset, side and state. | GET `/orders` plus the shared portfolio list |
| `/orders/:orderId` | Show current state, requested shares, submission and last update times. Show filled shares and USD price per share when reported. Link back to the portfolio. | GET `/orders/{id}`, then GET `/trades?orderId={id}` on execution |

Use the profile in the shell with theme selection and sign-out. Keep IDs in route parameters, request bodies and lookup keys. Resolve portfolio names from one owner-scoped list. If a name cannot be resolved, refresh that list once and show an explicit unavailable state. Never issue one lookup per history row. A copyable order reference belongs in detail only.

## Client structure and ownership

The checkout has a React 19 StrictMode starter, TypeScript, Vite 8, Oxlint and npm lockfile. [package.json](package.json) lists React and React DOM as runtime dependencies. [Vite](vite.config.ts) has React and devtools plugins, with no API proxy. Keep this stack. Propose React Router and TanStack Query for nested navigation and shared reads with cancellation, invalidation and polling. Use native forms, fetch and CSS. Defer a global store, component suite, generated SDK and chart library.

- `src/app/` owns providers, session boundary, routes and responsive shell. Keep `main.tsx` as the composition entry point.
- `src/features/auth/`, `portfolios/`, `orders/` and `trades/` own their wire types, requests and query keys. Keep the ticket, history and detail in orders. Trades initially needs only a fill lookup and display. Add market data when its contract exists.
- `src/shared/` holds HTTP handling, exact number and date formatting, tokens and reused controls. Keep domain status labels in orders. Extract common components when a second screen needs them.
- Use the URL for page, filters and trade preselection. Reset page when filters change. Validate portfolio selection against the signed-in user's list. Keep drafts and confirmation local. Query keys include session scope, resource, ID and normalized filters. Never copy fetched balances or lifecycle states into a second store.
- Use a small session provider with an in-memory bearer token and expiry from `expiresIn` in seconds. Fetch the profile after login. Reload requires login again under this proposal. On sign-out, expiry or protected 401, cancel reads, clear private data and discard pending client intents. Handle login 401 inline and 403 as denied access. No refresh or revocation route exists. Persist only theme preference.

### Browser boundary

Use relative `/api` URLs. Proxy that prefix in Vite development to the [gateway](../backend/gateway/src/main/resources/application.yaml) on localhost port 8080. In deployment route API traffic to the gateway before applying SPA fallback to client routes. Compose currently needs a frontend host for this. Direct cross-origin development would require CORS support for bearer and idempotency headers. Verify register, login, profile and a trader-only read through the gateway.

Centralize bearer headers, abort signals and HTTP status handling. Accept empty success bodies, plain text, JSON and empty security errors. Map validation to fields, conflicts to the specific action and connectivity failures to recoverable messages. Keep last successful reads visibly dated on refresh failure. Distinguish an empty list from a failed request. Disable automatic write retries.

Java BigDecimal and BigInteger values can lose precision in ordinary JSON parsing. Confirm wire ranges, scale and rounding before shipping money entry. Prefer agreed decimal strings for unrestricted values or a lossless JSON adapter for current numeric tokens. Keep input as text through validation and serialize exactly to the agreed format. Use exact arithmetic for available cash. Preserve negative amounts, whole shares and fill precision. Label USD and show timestamps with timezone. Keep replay timestamps distinct from application times.

## Submission and reconciliation

1. Validate required fields and positive integer quantity. Send `{portfolioId, asset, side, quantity, type: "MARKET"}` with side BUY or SELL. Preserve asset case. Show cash minus reserved cash and total holdings. Portfolio determines eligibility and buffered reservations. Never hardcode the buffer or infer sellable shares.
2. Generate one UUID `Idempotency-Key` per confirmed intent. Lock submission immediately and retain the key with the exact payload during uncertainty. On timeout or ambiguous server failure, offer same-key retry. A changed intent requires a fresh key. On 409 show the conflict and direct the user to history. After reload or session loss, check history before resubmitting because the in-memory key is gone. Portfolio creation lacks this guarantee, so refresh the list after an uncertain create.
3. HTTP 200 returns an existing or newly recorded order. Seed its detail, invalidate history and affected portfolio reads, then navigate to detail using the returned state. Map PENDING_APPROVAL to “Checking availability”, PENDING_EXECUTION to “Awaiting execution”, REJECTED to “Rejected” and EXECUTED to “Executed”. Handle CANCELED defensively. No cancellation action exists.
4. Poll visible pending detail or the visible history page containing pending rows every 3 seconds initially. Pause in background, refresh on focus, back off on errors and switch to manual refresh after one minute with the last known state visible. Stop on terminal state or unmount. An event delivery failure can leave an order pending indefinitely. Replaying a create key cannot repair it. See [order risks](../backend/order/docs/known-risks.md).
5. On execution look up the single full fill by order ID. An empty page means details are unavailable. Retry briefly and offer refresh. Refetch cash and positions on approval and terminal transitions, again after a short delay and on portfolio revisit. Order and Portfolio consume executions independently. Keep settlement unconfirmed even if a balance changed. Show reservation releases only as reported by Portfolio.

## Integration decisions

All proposed contract changes require approval. Priorities reflect which workflows depend on them.

| Priority | Observed gap | Smallest useful decision or change |
| --- | --- | --- |
| Before open-ended buying | [Market replay](../backend/market_data/src/tradebrim/events/price_updated.py) publishes asset, price and timestamp to Kafka. The gateway exposes no instrument list or latest quotes. An unknown price can reject a buy or stall execution. | Expose one authenticated snapshot list through the gateway backed by an existing price store, with exact asset, USD price, source timestamp and replay availability. Define freshness and replay clock. Refresh only while visible. Until then use holdings for sells and exact externally supplied symbols for supervised buys only. A discoverable priced buy ticket needs this read. |
| Before financial display | [Portfolio](../backend/portfolio/docs/rest-api.md) and [trade](../backend/execution/docs/rest-api.md) contracts lack a common browser-safe precision guarantee. | Agree numeric representation and accepted initial cash precision. Verify actual gateway samples before choosing the adapter. |
| Before showing available shares | PositionResponse exposes quantity alone. Pending orders cannot reliably reconstruct reservations. | Add reservedQuantity or availableQuantity. Until then label total shares and let the server validate sells. |
| Before confirming settlement | No per-order settlement read or portfolio version correlated to a fill. | If confirmation is required, expose owner-scoped settlement status by order ID from Portfolio. Otherwise show execution and separately refreshed balances. |
| History quality | [OrderResponse](../backend/order/docs/rest-api.md) lacks rejection reason, portfolio name and trade ID. OrderFilter lacks portfolioId. TradeDto lacks execution time. | Prioritize a safe rejection reason code and executedAt with defined clock. Use generic rejection and omit fill time meanwhile. Reuse trade search by orderId and portfolio names from the list. Add portfolioId filtering only for portfolio-specific history. Filtering one page locally would misstate results. |
| Deferred analytics | Positions lack cost basis and P&L. No valuation history or price series is routed. | Keep MVP to balances, shares and fills. Require defined valuation times, cost basis and historical reads before performance charts. |

Both searches return Spring pages with content, number, size, totalElements and totalPages. Use zero-based page and size 20, retain server ordering and adapt the envelope in one place. Verify the direct serialization on integration. Trade state filters refer to Execution's local record. Use Order for lifecycle. The existing trade list and detail endpoints suffice for future standalone fill browsing.

## Delivery sequence and checks

1. **Foundation and access.** Verify gateway responses and precision, set up proxy, routes, session and shell. Use the existing theme-specific SVGs in `src/assets/branding/` and TB favicon. Centralize DESIGN tokens, start dark, support persisted light and system modes. Verify registration, login, guarded deep links and expiry. [Auth API](../backend/auth/docs/API.md)
2. **Portfolio.** Deliver empty state, creation, duplicate-name recovery, balances and holdings. Check positive initial USD, name constraints, reserved cash, negative balances and missing positions. Keep total shares explicit.
3. **Order history and detail.** Implement paged search, filter navigation, direct detail, status refresh and fill lookup before enabling writes. Verify inaccessible records, delayed fills and independent portfolio refresh.
4. **Trading.** Connect the reviewed ticket to existing reads and idempotent submission. Verify buy, sell, rejection, double-click suppression and recovery after a lost response. Gate general buy discovery on the quote decision. Add quote polling only once available.
5. **Release review.** Run npm run lint and npm run build from frontend. Walk the simulated workflow through the gateway. Inspect desktop sidebar and narrow navigation, keyboard focus, announced status changes, reduced motion, both palettes, long values and table overflow. Use Inter, tabular right-aligned figures and text alongside status colors. Verify missing values never render as zero.

These are proposed implementation checks. The review used repository source and documentation without running the services.
