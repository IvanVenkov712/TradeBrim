# Docker deployment

For downstream delivery, run the [Debezium relay](../../../docs/deployment.md#trading-event-delivery) against this service database and the same Kafka cluster. A standalone service can accumulate committed outbox rows while the relay is offline.

Run these commands from `backend/portfolio` with Docker configured for Linux containers. The build uses the Maven Wrapper and Java 21. The runtime starts the packaged Spring Boot application as UID and GID `10001` with the `prod` profile.

## Prepare the dependencies

- Provision the Portfolio PostgreSQL database. The database user needs permission to apply Liquibase migrations and access the resulting tables. Liquibase applies pending migrations at startup, then Hibernate validates the schema. Review the [migration notes](architecture.md#data-ownership) before upgrading an existing database.
- Provision Kafka topics `orders`, `market-data`, `portfolio-events`, `orders.portfolio.DLT`, and `market-data.portfolio.DLT`. Each dead-letter topic needs at least as many partitions as its source topic because recovery preserves the original partition. [Kafka contracts](../../docs/kafka-events.md)
- Place the Auth Service's X.509 RSA public key at `keys/public.pem` and make it readable by the container user. Obtain a valid Auth Service JWT with the `TRADER` role for the HTTP check.
- Use a Docker network that can reach PostgreSQL and Kafka. The example uses an existing network called `tradebrim`. Both the bootstrap addresses and the advertised Kafka broker addresses must be reachable from the container.

## Build and start

```sh
docker build --pull -t tradebrim/portfolio:local .
```

Create a local `.env.portfolio` file with the following variables. Replace the example addresses and credentials with values for your deployment.

| Variable | Value |
| --- | --- |
| `DB_URL` | PostgreSQL JDBC URL, for example `jdbc:postgresql://postgres:5432/tradebrim_portfolio`. |
| `DB_USERNAME` | Portfolio database user. |
| `DB_PASSWORD` | Portfolio database password. |
| `KAFKA_BOOTSTRAP_SERVERS` | Comma-separated Kafka broker addresses, for example `kafka:9092`. |
| `PUBLIC_KEY_PATH` | `file:/run/keys/public.pem`, matching the bind mount below. |

```powershell
docker run -d --name tradebrim-portfolio --network tradebrim --restart unless-stopped --env-file .env.portfolio --mount "type=bind,source=$($PWD.Path)/keys/public.pem,target=/run/keys/public.pem,readonly" -p 127.0.0.1:8081:8080 tradebrim/portfolio:local
```

In Bash, use `$PWD/keys/public.pem` as the mount source. The example publishes container port `8080` on host port `8081` to avoid a conflict with Order's deployment example. A gateway on the same Docker network can use `http://tradebrim-portfolio:8080` directly. Omit `-p` if access through the gateway is sufficient.

## Verify the deployment

Set `PORTFOLIO_TOKEN` to the trader JWT and run these checks in PowerShell.

```powershell
docker logs --tail 100 tradebrim-portfolio
curl.exe --fail-with-body -H "Authorization: Bearer $env:PORTFOLIO_TOKEN" http://localhost:8081/api/portfolios/all
```

In Bash, use `curl` and `$PORTFOLIO_TOKEN`. Expect HTTP `200` with the trader's portfolio list. Check the logs for Liquibase startup and assignment of Kafka partitions for both consumer groups. For an end-to-end check, submit an order in a test environment with Market Data, Order Management, and Order Execution running, then check the resulting portfolio balance or position. [Portfolio REST API](rest-api.md)

To deploy a new version, build or pull the new image, stop the old container with `docker stop tradebrim-portfolio`, and remove it with `docker rm tradebrim-portfolio`. Repeat the run command with the new image tag. Portfolio data persists in PostgreSQL.
