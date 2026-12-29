# Docker deployment

For downstream delivery, run the [Debezium relay](../../../docs/deployment.md#trading-event-delivery) against this service database and the same Kafka cluster. A standalone service can accumulate committed outbox rows while the relay is offline.

Run the commands from `backend/execution` with Docker configured for Linux containers. The build uses Java 21 and the Maven Wrapper. The runtime starts the packaged application with the `prod` profile as UID and GID `10001`.

## Prepare PostgreSQL, Kafka, and the public key

- Provision the Execution PostgreSQL database. The database user needs permission to apply Liquibase migrations and access the resulting tables. Liquibase applies pending migrations at startup, then Hibernate validates the schema.
- Provision `orders`, `market-data`, `orders.execution.DLT`, and `market-data.execution.DLT`. Each dead-letter topic needs at least as many partitions as its source because recovery preserves the original partition. [Kafka contracts](../../docs/kafka-events.md)
- Place the Auth Service's RSA X.509 public key at `keys/public.pem` and make it readable by the container user. Use the key that matches the Auth Service signing key. [Auth Service key setup](../../auth/README.md)
- Use a Docker network that can reach PostgreSQL and Kafka. The example uses an existing network called `tradebrim`. Both the bootstrap addresses and the advertised Kafka broker addresses must be reachable from the container.

## Build and start

```sh
docker build --pull -t tradebrim/execution:local .
```

Create a local `.env.execution` file with the following variables. Supply your deployment's addresses and credentials.

| Variable | Value |
| --- | --- |
| `DB_URL` | PostgreSQL JDBC URL, for example `jdbc:postgresql://postgres:5432/tradebrim_execution`. |
| `DB_USERNAME` | Execution database user. |
| `DB_PASSWORD` | Execution database password. |
| `KAFKA_BOOTSTRAP_SERVERS` | Comma-separated bootstrap addresses, for example `kafka:9092`. |
| `JWT_PUBLIC_KEY_PATH` | `file:/run/keys/public.pem`, matching the bind mount below. |

Keep `.env.execution` out of version control. Docker reads it when starting the container, and `.dockerignore` excludes it from the build context.

```powershell
docker run -d --name execution-service --network tradebrim --restart unless-stopped --env-file .env.execution --mount "type=bind,source=$($PWD.Path)/keys/public.pem,target=/run/keys/public.pem,readonly" -p 127.0.0.1:8084:8080 tradebrim/execution:local
```

In Bash, use `$PWD/keys/public.pem` as the mount source. The example publishes container port `8080` on host port `8084`, matching the local gateway default. A gateway on the same Docker network can use `http://execution-service:8080`. Omit `-p` if access through the gateway is sufficient.

## Verify the deployment

Set `EXECUTION_TOKEN` to a valid Auth Service JWT with the `TRADER` role and run these checks in PowerShell.

```powershell
docker logs --tail 100 execution-service
curl.exe --fail-with-body -H "Authorization: Bearer $env:EXECUTION_TOKEN" http://localhost:8084/api/trades
```

In Bash, use `curl` and `$EXECUTION_TOKEN`. Check the logs for Liquibase completion, web server startup, and Kafka partition assignment. Expect HTTP `200` with a page of trades belonging to the caller. A fresh database returns an empty page. [Trade REST API](rest-api.md)

## Update the service

Build or pull the new image. Stop the old container with `docker stop execution-service`, remove it with `docker rm execution-service`, and repeat the run command with the new image tag. Trade data persists in PostgreSQL.
