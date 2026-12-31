# TradeBrim

Practice stock trading with virtual dollars. TradeBrim replays historical stock prices so you can watch a chart move, place a market order and see what you paid. Every trade is simulated.

![TradeBrim showing the AMZN chart and a market order for 25 shares](docs/screenshots/trade-amzn-market-order.png)

## What you can explore

- **Follow the market.** Switch between stocks and watch the chart update as prices arrive. When the replay ends, the last quotes stay visible.
- **Try different strategies.** Create separate portfolios with your choice of starting cash. Buy the same stock in each at different times and compare your execution prices.
- **Trace every trade.** Compare an order's estimated value with its final cost, see why an order was rejected and check how much cash or how many shares you have left.

## Quickstart

Open [TradeBrim locally](http://localhost:3000) once the app is running. For a first-time installation, see [Technical documentation](#technical-documentation) below.

1. Select **Create account**. Enter your username, full name, email and a password of at least 12 characters. Select **Create account**, then **Sign in** with your username and password.
2. Open **Portfolios** and select **Create portfolio**. Enter `Practice` for **Portfolio name** and `10000` for **Starting cash (USD)**.
3. Select **Create portfolio** and open **Practice**. You should see **$10,000** in available cash.

## Your first trade

Buy two shares of Apple, sell one and follow the changes in **Practice**. You'll finish with one share and a record of both trades.

### 1. Pick a stock and estimate the cost

Open **Trade** and select **AAPL** once a price appears. In **Market order**, check that **Asset** shows **AAPL**, choose **Practice** under **Portfolio** and enter `2` in **Shares**. TradeBrim accepts whole shares.

![AAPL price chart and a two-share market order for Practice](docs/screenshots/trade.png)

Check **Est. value**. At a quote of $200 per share, two shares would cost about $400. By default, TradeBrim temporarily reserves an extra 5% on buys, so you'd need $420 available for that order.

**Buy submits the order immediately.** Check the symbol, portfolio and quantity, then select **Buy**. The price can move before the trade goes through.

### 2. Find the price you paid

Follow the order link on **Trade** or open **Orders** and select the symbol for your purchase. In **Order details**, look for **Executed** and check **Execution** for the price per share.

![Order details showing an executed purchase of two AAPL shares at $203.47 per share](docs/screenshots/execution.png)

If you're waiting for a result, select **Refresh** or use **All statuses** in **Orders** to filter the history.

| Status | What it means |
| --- | --- |
| Awaiting approval | TradeBrim is checking your order. |
| Approved · awaiting execution | TradeBrim has set aside cash or shares for the trade. |
| Executed | The full quantity traded. Your portfolio may take a moment to update. |
| Rejected | No shares traded. Open **Order details** to see the reason. |

If you lose the connection before confirmation, check **Orders** first. If you're still unsure whether the order went through, use **Retry same order** on **Trade** to avoid submitting a duplicate.

### 3. Check your cash and shares

Follow the portfolio link in **Order details** or open **Practice** from **Portfolios**. Look for two AAPL shares under **Positions**. If the cash still appears reserved, select **Refresh**.

![Practice with $9,593.07 available, no reserved cash and two AAPL shares](docs/screenshots/portfolio.png)

**Available cash** is what you can spend. **Reserved cash** is set aside for orders. **Total cash** includes both. Once the purchase settles, the simulator releases any unused buffer. Your own balance will depend on the execution price.

### 4. Sell one share

Return to **Trade**, select **AAPL** and **Practice**, and change **Shares** to `1`. You can sell shares you own that aren't already reserved for another order.

**Sell submits the order immediately.** Select **Sell**, then check the execution price in **Orders**. Compare it with your purchase price to see how much you gained or lost on that share.

Reopen **Practice**. Once the sale settles, **Total shares** for AAPL should read `1`, and **Available cash** should increase by the sale proceeds. If you sell the last share later, the row can still appear with zero shares.

## Customize your workspace

Use **Toggle sidebar** at the bottom of the sidebar to give the chart more room. Under **Appearance**, choose the moon for dark mode, the sun for light mode or the monitor to follow your system settings.

| Dark mode | Light mode |
| --- | --- |
| ![GOOG chart in dark mode with the sidebar collapsed](docs/screenshots/trade-goog-dark.png) | ![GOOG chart in light mode with the sidebar collapsed](docs/screenshots/trade-goog-light.png) |

## Technical documentation

- [Install and verify TradeBrim with Docker Compose](docs/deployment.md)
- [Trading rules, buying power and settlement](backend/docs/trading-rules.md)
- [Market data replay and quote sources](backend/market_data/README.md)
- [Frontend setup and manual checks](frontend/README.md)
- [Backend architecture, API contracts and testing](backend/README.md)
- [Realtime updates and WebSocket subscriptions](backend/realtime/README.md)
- [Transactional outbox and event delivery](backend/docs/transactional-outbox.md)
- [Original product plan and future ideas](Plan.md)
