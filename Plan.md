# TradeBrim original product plan

This design record captures the original MVP proposal. Several details changed during implementation, including the choice of services, user-selected starting cash per portfolio, and settlement of buys that exceed the reserved cash. See the [current product overview](README.md), [deployed architecture](backend/docs/architecture.md), and [trading rules](backend/docs/trading-rules.md) for current behavior.

## 1. MVP scope

The MVP is a paper trading platform for stocks. Users follow prices from a CSV replay, submit orders manually, and track their orders and portfolios. Each newly registered user starts with $10,000 in virtual USD.

- The UI supports registration, sign-in, order submission, order status, cash balance, and stock positions.
- Each order specifies one stock, a `BUY` or `SELL` side, and a positive whole number of shares. The only order type is `MARKET`.
- A buy is limited by available virtual cash. A sell is limited by available shares already held in the portfolio.
- The simulator uses the latest price it knows for the stock from the CSV replay when it attempts to execute the order. The price can change between order creation, the availability check, and execution.
- The simulator either fills the entire quantity in one execution or produces no fill.

## 2. Order lifecycle

```mermaid
stateDiagram-v2
    direction TB
    state "Created" as Created
    state "Pending availability check" as PendingCheck
    state "Pending execution" as PendingExecution
    state "Filled" as Filled
    state "Rejected" as Rejected

    [*] --> Created
    Created --> PendingCheck
    PendingCheck --> PendingExecution: Availability confirmed and reserved
    PendingCheck --> Rejected: Insufficient cash or shares
    PendingExecution --> Filled: Full fill recorded
```

1. **Created.** Order Management records the order. The submission contract will define how an idempotency key prevents duplicate creation on retry.
2. **Pending availability check.** Portfolio checks and reserves the required cash or shares in one atomic operation. If funds or shares are insufficient, Order Management records the rejection and the user can see the reason.
3. **Pending execution.** An approved order waits for the simulator. A buy's initial cash reservation can differ from the final cost because the simulator prices the order at execution. The full cost must be covered before recording a fill.
4. **Filled.** Execution records the full fill. Order Management records the resulting status, and Portfolio applies the fill to cash, positions, and the reservation. If a fill is delivered again, its `fill_id` lets Portfolio apply it only once.

A sell-first rule remains a possible execution priority among orders from the **same user**. Atomic reservation enforces availability regardless of the order in which requests arrive.

## 3. Architecture

The target architecture is event-driven microservices. A modular monolith is an option for the MVP. The MVP deployment choice is open, including the option of separating Market Data first to exercise event-driven communication during the CSV replay.

| Component | Responsibility |
| --- | --- |
| Auth | Owns user credentials and role assignments and handles registration and sign-in. |
| Order Management | Creates orders, owns their lifecycle, and exposes their status to the user. |
| Portfolio | Owns virtual cash and positions, atomically checks and reserves availability, and applies fills. It handles the MVP risk check. |
| Order Execution | Acts as the paper broker, simulates fills, and owns the execution records. Slippage and commissions are part of the execution model discussed for the platform. |
| Market Data | Replays CSV price data for the MVP and provides the price feed used by the UI and the simulator. |
| Statistics | Produces the portfolio statistics and timelines planned after the MVP. |
| Risk Management | Remains a possible component for the target architecture. The MVP availability check lives in Portfolio. |

### Target service layout

```mermaid
flowchart LR
    subgraph Core["Trading services"]
        direction TB
        OM["Order Management"]
        P["Portfolio"]
        EX["Order Execution"]
        MD["Market Data"]
    end

    BUS["Event Bus"]

    subgraph Support["Supporting services"]
        direction TB
        A["Auth"]
        S["Statistics"]
        R["Risk Management"]
    end

    Core --- BUS
    BUS --- Support
```

The diagram shows the target service groups and shared event infrastructure. The diagram in the original plan gives services their own databases. The data models below retain the sketched ownership boundaries. The next design step will determine the actual interactions and which use direct calls or messaging.

## 4. Data models

### Auth

```mermaid
erDiagram
    ROLES ||--o{ USERS : assigned_to
    ROLES ||--o{ ROLE_RIGHTS : grants
    RIGHTS ||--o{ ROLE_RIGHTS : included_in

    USERS {
        id id PK
        string username UK
        string email UK
        string password_hash
        id role_id FK
    }
    ROLES {
        id id PK
        string name UK
    }
    ROLE_RIGHTS {
        id role_id PK, FK
        id right_id PK, FK
    }
    RIGHTS {
        id id PK
        string name UK
    }
```

### Portfolio

```mermaid
erDiagram
    PORTFOLIOS ||--o{ POSITIONS : holds
    ASSETS ||--o{ POSITIONS : identifies

    PORTFOLIOS {
        id id PK
        id user_id
        decimal cash
    }
    ASSETS {
        id id PK
        string name UK
        string type "Optional in the original sketch"
    }
    POSITIONS {
        id portfolio_id PK, FK
        id asset_id PK, FK
        int quantity
    }
```

The original model tracks cash and position quantity. The revised plan also requires Portfolio to track what is reserved so it can calculate what is available. The reservation schema is open.

### Order Management and Order Execution

```mermaid
erDiagram
    ORDERS ||..o| TRADES : produces

    ORDERS {
        id id PK
        id user_id
        string type
        string side
        string status
        id asset
        int quantity
    }
    TRADES {
        id id PK
        id order_id
        int execution_quantity
        decimal execution_price
        timestamp executed_at
    }
```

Order Management owns `ORDERS`. Order Execution owns `TRADES`. The dashed line shows the logical relationship between the records. In the MVP a rejected or pending order has zero fills, and a filled order has one fill for the full requested quantity.

## 5. Development roadmap

### Durable trading events

The browser-based market-order MVP runs as microservices. [Realtime](backend/realtime/README.md) delivers prices and private trading notifications to the [frontend](frontend/README.md#session-and-updates). The [transactional outbox](backend/docs/transactional-outbox.md) milestone covers the following implementation tasks.

- [x] Add Liquibase outbox tables and transactional publishers to Order, Portfolio and Execution.
- [x] Persist creation, reservation decisions, fills and negative-cash alerts with their business changes.
- [x] Configure logical replication, per-database publications and Debezium routing in Compose.
- [x] Gate connector registration on database readiness and check connector and task status at startup.
- [x] Update service integration assertions to inspect stored outgoing events.
- [x] Verify [Compose startup and delivery after an Execution connector pause](backend/docs/transactional-outbox.md#local-verification).
- [ ] Verify recovery after a worker crash and duplicate replay across services.
- [ ] Define retention and safe cleanup for outbox rows. Reconciliation remains open.

### Original proposed stages

| Stage | Scope |
| --- | --- |
| 1. MVP | CSV replay, manual market orders, the order lifecycle, virtual balances and positions, and the basic UI. |
| 2. Statistics | Equity curve, drawdown, indicators, and order and price timelines. |
| 3. Strategies and data sources | Start with predefined, portfolio-aware strategies. Explore custom strategies submitting orders through an API and additional data sources. The original options include historical data replay, a live market data API, and synthetic price generation with a random walk. |
| 4. Microservices | Migrate to the target architecture if the MVP starts as a modular monolith. |
| 5. More order behavior | Add limit and stop orders, deferred and scheduled orders, and cancellation. A rebalance can appear as one operation to the user while issuing multiple single-stock orders internally. Short selling is also a later possibility. |
| 6. Partial fills | Allow multiple executions to fill one order. |
| 7. Real trading | Explore real payments and order execution through a broker. |
| 8. Additional assets | Consider assets beyond stocks, such as crypto. |
| 9. FIX | Consider FIX for a future integration that requires it. |

## 6. Next design steps

1. **Walk through three scenarios.** Trace a successful purchase, two simultaneous purchases with cash for only one, and an interruption after a fill is recorded but before Portfolio applies it. For each, specify what the client sees immediately and what happens on retry.
2. **Resolve the open behavior.** Specify what happens if the execution price makes a buy cost more than its initial reservation, or if the simulator has no price for the stock. Define what the user sees while a recorded fill is still being applied to the portfolio.
3. **Draft the contracts.** Start with submitting an order, reading its status, checking and reserving availability, and reporting and applying a fill. For each interaction, identify the caller or producer, the recipient, the input, the outcome, and the retry behavior.
4. **Choose the communication mechanism for each interaction.** Identify queries, commands, and events. Then choose between local calls in a modular monolith, direct HTTP/REST or gRPC calls between services, and asynchronous messaging through the event infrastructure.
