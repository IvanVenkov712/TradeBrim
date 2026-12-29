# Portfolio Service

The Portfolio Service owns TradeBrim portfolios, USD cash balances, asset positions, and order reservations. It approves market orders against available resources and settles trades reported by Order Execution. It exposes portfolio data over HTTP, exchanges trading events over Kafka, and stores its state in PostgreSQL.

Portfolio stores each decision with its reservation outcome and any cash shortfall with settlement. Debezium relays both through the [transactional outbox](../docs/transactional-outbox.md).

Local development requires Java 21, PostgreSQL, Kafka, and the Auth Service public key. See the [local development guide](docs/local-development.md) for configuration and startup.

## Documentation

- [REST API](docs/rest-api.md) covers authentication, endpoints, and response fields.
- [Architecture](docs/architecture.md) covers service boundaries, Kafka flows, storage, and transactions.
- [Trading and settlement policies](docs/trading-policies.md) covers approval, reservations, execution, and current implementation gaps.
- [Testing](docs/testing.md) covers the test layout and how to run each suite.
- [Docker deployment](docs/deployment.md) covers building, configuring, running, and verifying the container.

[Backend Kafka contracts](../docs/kafka-events.md#portfolio-events)
