# TradeBrim

TradeBrim is a paper trading simulator for stocks. Follow historical prices as they replay, buy or sell shares with virtual dollars, and see how each trade changes your cash and holdings.

The trading MVP uses a [transactional outbox](backend/docs/transactional-outbox.md) for order creation, decisions, fills and cash shortfall alerts.

**Project status.** The current build includes a browser interface for accounts, portfolios, market quotes, and order history. It simulates full market-order fills. The bundled feed replays a CSV, with Yahoo Finance quotes available as an optional input. All trades are simulated.

See [Realtime and WebSocket/STOMP connections](backend/realtime/README.md) for local setup, authentication, subscriptions and event payloads.

## Try a trading session

1. Start the stack with [Docker Compose](docs/deployment.md) and open [TradeBrim on localhost](http://localhost:3000).
2. Register and sign in. In **Portfolios**, create a portfolio and choose its starting balance in virtual USD.
3. In **Trade**, choose a symbol with a published price. Select your portfolio, enter a whole number of shares, and review and submit a market buy.
4. Open the order details to follow its status and see the fill price once it is available. Return to your portfolio to check cash and shares. Settlement can finish after the order shows a fill. Refresh if the balances still reflect the reservation. To try a sell, use shares the portfolio already holds.

The replay starts with the service and retains the latest published quotes after it ends. An order can fill at a different price from the one shown when you submit it. Orders fill in full or receive no fill. The simulator supports whole shares and uses virtual USD. See the [trading rules](backend/docs/trading-rules.md) for buying power, rejection, and settlement.

## Technical documentation

The React frontend uses the gateway for HTTP requests and WebSocket connections. Realtime streams prices and sends private order and cash shortfall notifications. Auth handles accounts, Order tracks status, Portfolio reserves cash or shares and settles fills, and Execution prices and records simulated trades. Market Data supplies quotes. The backend exchanges order and price events over Kafka and stores trading state in PostgreSQL.

- [Deployment and verification](docs/deployment.md)
- [Backend architecture, API contracts, and testing](backend/README.md)
- [Frontend setup and manual checks](frontend/README.md)
- [Original product plan and future ideas](Plan.md)

TradeBrim is an educational project for simulated trading and software engineering.
