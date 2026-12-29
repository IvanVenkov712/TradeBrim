# Docker deployment

For downstream delivery, run the [Debezium relay](../../../docs/deployment.md#trading-event-delivery) against this service database and the same Kafka cluster. A standalone service can accumulate committed outbox rows while the relay is offline.

Run the commands from `backend/order` on a Docker host configured for Linux containers. The build uses the Maven Wrapper and Java 21. The runtime image runs the Spring Boot JAR as UID and GID `10001` with the `prod` profile active.

## Prepare the dependencies

- Provision the `tradebrim_order` PostgreSQL database and give the configured database user permission to apply Liquibase migrations. On startup, Liquibase applies pending changes and Hibernate validates the schema.
- Provision Kafka topics `orders` and `orders.order.DLT`. Give the dead-letter topic at least as many partitions as `orders` because the error handler preserves the original partition number.
- Place the Auth Service's X.509 RSA public key at `keys/public.pem`. The container user needs read access to the mounted file. For the HTTP check, obtain a valid Auth Service JWT with the `TRADER` role.
- Use an existing Docker network if PostgreSQL or Kafka runs in containers. The example uses `tradebrim`. Set the database and broker addresses to values reachable from the Order container, including the addresses returned by Kafka's advertised listeners.

## Build and start

```sh
docker build -t tradebrim/order:local .
```

Use [`.env.example`](../.env.example) as the template for a local `.env` file. Fill in the deployment values before starting the container.

| Variable | Value |
| --- | --- |
| `DB_URL` | PostgreSQL JDBC URL, for example `jdbc:postgresql://postgres:5432/tradebrim_order`. |
| `DB_USERNAME` | PostgreSQL user. |
| `DB_PASSWORD` | PostgreSQL password. |
| `KAFKA_BOOTSTRAP_SERVERS` | Kafka bootstrap addresses, for example `kafka:9092`. |
| `JWT_PUBLIC_KEY_PATH` | `file:/run/keys/public.pem`, matching the bind mount below. |
| `SERVER_PORT` | `8080` for the port mapping below. |

Run the container in PowerShell. Change `--network` to match your Docker network. For externally hosted dependencies reachable on Docker's default network, omit the `--network` option.

```powershell
docker run -d --name tradebrim-order --network tradebrim --restart unless-stopped --env-file .env --mount "type=bind,source=$($PWD.Path)/keys/public.pem,target=/run/keys/public.pem,readonly" -p 127.0.0.1:8080:8080 tradebrim/order:local
```

In Bash, use `$PWD/keys/public.pem` as the mount source. The example publishes port 8080 on the Docker host's loopback interface. For a gateway on the same Docker network, the gateway can use `http://tradebrim-order:8080` and you can omit `-p`.

## Verify the deployment

```powershell
docker logs --tail 100 tradebrim-order
curl.exe -i -H "Authorization: Bearer $env:ORDER_TOKEN" http://localhost:8080/api/orders
```

Set `ORDER_TOKEN` to the trader JWT before running the HTTP check. Expect HTTP `200` with a page of the trader's orders. In Bash, use `curl` and `$ORDER_TOKEN`. Check the container logs for Liquibase, key loading, and Kafka connectivity errors. For an end-to-end check, [create an order](rest-api.md#create-an-order) and confirm that it reaches the expected state with Portfolio and Order Execution running.

To deploy a new version, build or pull the new image, remove the old container with `docker stop tradebrim-order` followed by `docker rm tradebrim-order`, then repeat the run command with the new image tag. Order data persists in PostgreSQL.
