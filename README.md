# TradeBrim

TradeBrim is a paper trading simulator for stocks. Follow historical prices as they replay, buy or sell shares with virtual dollars, and see how each trade changes your cash and holdings.

The trading MVP uses a [transactional outbox](backend/docs/transactional-outbox.md) for order creation, decisions, fills and cash shortfall alerts.

**Project status.** The current build includes a browser interface for accounts, portfolios, market quotes, and order history. It simulates full market-order fills. The bundled feed replays a CSV, with Yahoo Finance quotes available as an optional input. All trades are simulated.

See [Realtime and WebSocket/STOMP connections](backend/realtime/README.md) for local setup, authentication, subscriptions and event payloads.

![TradeBrim with the AMZN chart and a market order for 25 shares in the myFirst portfolio](docs/screenshots/trade-amzn-market-order.png)

## Try a trading session

### Sign in and fund a portfolio

1. Start the stack with [Docker Compose](docs/deployment.md) and open [TradeBrim on localhost](http://localhost:3000).
2. Select **Create account**. Enter a username, full name, email and a password of at least 12 characters. Select **Create account**, then **Sign in** with your username and password.
3. In **Portfolios**, select **Create portfolio**. Enter `Practice` for **Portfolio name** and `10000` for **Starting cash (USD)**. Select **Create portfolio**, then open **Practice** to check your available cash.

### Buy shares

1. Open **Trade** and select a symbol with a published price, such as **AAPL**. The chart follows the selected symbol. The default CSV replay starts with the market data service and keeps the last quotes visible when playback ends.
2. In **Market order**, check **Asset**, choose **Practice** under **Portfolio** and enter `2` in **Shares**. Use positive whole numbers. Check **Est. value** and leave room for the default 5% cash buffer the simulator reserves on buys.
3. **Buy submits the market order immediately.** Check the symbol, portfolio and quantity before clicking. The execution price can change after submission.

![Trade screen with AAPL selected, its price chart and a two-share market order for Practice](docs/screenshots/trade.png)

### Check the execution

Open **Orders** and use **All statuses** to filter the history. Match the portfolio, side, quantity and submission time, then select the asset symbol to open **Order details**. You can also open the order link on **Trade** immediately after submitting.

![Order history for myFirst showing executed AMZN trades and a rejected sale of 10 shares](docs/screenshots/order-history.png)

- **Awaiting approval** means the simulator is checking the order. **Approved ? awaiting execution** means it has reserved cash or shares. Wait for an update or select **Refresh**.
- **Executed** means the entire quantity filled. Check **Execution** for the price per share. Portfolio balances can update a little later.
- **Rejected** means no shares traded. Read the reason in **Order details** and check available cash or holdings before placing another order.

If the connection drops before you receive confirmation, check **Orders** first. If submission is still uncertain, use **Retry same order** on **Trade** to reuse the original request key and avoid a duplicate.

![Order details showing an executed purchase of two AAPL shares at $203.47 per share](docs/screenshots/execution.png)

### Check settlement and sell shares

Open the portfolio link in **Order details** or select **Portfolios** ? **Practice**. **Available cash** is what you can spend. **Reserved cash** is held for orders. **Total cash** includes both. Select **Refresh** if the purchase still appears as a reservation. In this example, **Positions** shows two AAPL shares after settlement.

![Practice after settlement with $9,593.07 available, no reserved cash and two AAPL shares](docs/screenshots/portfolio.png)

To sell one share, return to **Trade**, select **AAPL** and **Practice**, enter `1` in **Shares** and select **Sell**. This submits immediately. You can sell only shares you own that are free of other reservations. Check **Orders** for the fill, then reopen **Practice** to verify the remaining share and the sale proceeds. Select **Sign out** when finished.

See the [trading rules](backend/docs/trading-rules.md) for buying power, rejection and settlement.

### Read a portfolio after selling

Check **Total shares** for each asset. A row can stay visible after you sell the last share. In **myFirst**, both AAPL and AMZN show zero shares. With no cash reserved, the full $9,993.18 is available to trade.

![Cash balances and zero remaining shares of AAPL and AMZN in myFirst](docs/screenshots/portfolio-cash-and-positions.png)

### Customize the trading screen

Use **Toggle sidebar** at the bottom of the sidebar to give the chart more room. Under **Appearance**, choose the moon for dark mode, the sun for light mode or the monitor to follow your system settings.

| Dark mode | Light mode |
| --- | --- |
| ![GOOG chart and market order in dark mode with the sidebar collapsed](docs/screenshots/trade-goog-dark.png) | ![GOOG chart and market order in light mode with the sidebar collapsed](docs/screenshots/trade-goog-light.png) |

## Technical documentation

The React frontend uses the gateway for HTTP requests and WebSocket connections. Realtime streams prices and sends private order and cash shortfall notifications. Auth handles accounts, Order tracks status, Portfolio reserves cash or shares and settles fills, and Execution prices and records simulated trades. Market Data supplies quotes. The backend exchanges order and price events over Kafka and stores trading state in PostgreSQL.

- [Deployment and verification](docs/deployment.md)
- [Backend architecture, API contracts, and testing](backend/README.md)
- [Frontend setup and manual checks](frontend/README.md)
- [Original product plan and future ideas](Plan.md)

TradeBrim is an educational project for simulated trading and software engineering.
