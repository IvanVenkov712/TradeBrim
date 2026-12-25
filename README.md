# Live Trading System

A trading platform for simulated order execution and portfolio management using replayed market data.

The project aims to model the lifecycle of a trade in a continuously running system, with a particular focus on service boundaries, asynchronous communication, concurrency, and data consistency.

**Status:** Auth, Portfolio, Market Data services and the gateway are almost ready. The features described below represent the intended scope of the initial release.

## Overview

Users can submit trading orders, monitor their execution status, and manage virtual portfolios. Historical market data is replayed as a stream of price updates, allowing the system to simulate live trading without connecting to a real exchange or broker.

Unlike a traditional backtesting engine, the platform processes orders and market updates as they arrive, maintaining portfolio state throughout an active trading session.

## MVP Scope

- User accounts and virtual USD balances.
- Manual market buy and sell orders for individual stocks.
- Trading in whole shares only.
- Historical market data replay from CSV files.
- Order validation, resource reservation, and execution tracking.
- Simulated execution at the latest known market price at execution time.
- Full execution or no execution; partial fills are not supported.
- Portfolio management, including cash balances and stock holdings.
- Order history and execution details.

## System Architecture

The system is intended to explore microservices and event-driven architecture. The following components represent logical responsibilities rather than a finalized deployment topology.

| Component | Responsibility |
| --- | --- |
| Market Data | Replay historical price data and publish market updates. |
| Order Management | Accept orders, manage their lifecycle, and track their status. |
| Execution | Simulate order execution and record execution outcomes. |
| Portfolio | Maintain balances and positions, validate available resources, and manage reservations and settlement. |
| Identity & Access | Authenticate users and control access to their orders and portfolios. |

Availability checks are handled by the Portfolio component in the MVP. A dedicated risk management service is not required for this release.

## Order Lifecycle

The normal successful order flow is:

```mermaid
flowchart LR
    A[Created] --> B[Awaiting availability check]
    B --> C[Awaiting execution]
    C --> D[Fully executed]
```

1. A user submits a market buy or sell order for one instrument.
2. Order Management records the order and initiates an availability check.
3. Portfolio atomically checks and reserves the required cash or shares.
4. Execution determines the execution price using the latest known market price at that time.
5. A successful execution is settled against the portfolio, and the order lifecycle is completed.

The diagram illustrates the successful path only. Unsuccessful availability checks and execution failures must be handled without leaving resources permanently reserved.

## Trading Rules

- Each order targets exactly one financial instrument and has one side: `BUY` or `SELL`.
- Order quantities are positive integers.
- Cash and positions must not be overspent or oversold, including when multiple orders are processed concurrently.
- Short selling, leverage, and margin trading are outside the MVP scope.
- A market order does not guarantee the price observed when it was submitted or when its resources were reserved.

Market prices may change between order submission, resource reservation, and execution. The policy for handling an execution price that exceeds reserved cash remains an open design decision.

## Engineering Goals

- Clear ownership of domain state and responsibilities.
- Safe concurrent processing of orders and portfolio updates.
- Reliable asynchronous communication between components.
- Idempotent processing to prevent duplicate executions or balance updates.
- Explicit handling of failures and inconsistent intermediate states.
- Traceable order lifecycles and execution outcomes.
- Automated testing of trading rules, concurrency, and failure scenarios.

These are design objectives, not claims about implemented guarantees.

## Roadmap

### Initial Release

- [ ] Define the domain model and service boundaries.
- [ ] Implement market data replay.
- [ ] Implement user accounts and virtual portfolios.
- [ ] Implement manual market order submission and lifecycle management.
- [ ] Implement atomic resource validation and reservation.
- [ ] Implement simulated execution and portfolio settlement.
- [ ] Test end-to-end workflows, concurrent orders, and failure recovery.

### Future Extensions

- Additional order types, such as limit and stop orders.
- Partial execution and more realistic execution models.
- Advanced risk management.
- Automated trading strategies.
- Live market data providers.
- External broker integration.

## Technology Stack and Setup

The technology stack, communication protocols, persistence model, and deployment configuration have not yet been finalized. Setup and usage instructions will be added once a runnable implementation is available.

## Disclaimer

This is an educational software engineering project and a trading simulator. It does not execute real financial transactions or provide financial advice.
