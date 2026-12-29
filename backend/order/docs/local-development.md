# Local development

For downstream delivery, run the [Debezium relay](../../../docs/deployment.md#trading-event-delivery) against this service database and the same Kafka cluster. A standalone service can accumulate committed outbox rows while the relay is offline.

Run the commands from the Order Service directory, which contains `mvnw` and `mvnw.cmd`.

## Prerequisites

- JDK 21. Check `java -version` and set `JAVA_HOME` to the JDK 21 installation used by the Maven Wrapper.
- A running PostgreSQL instance with a database named `tradebrim_order` and credentials that allow Liquibase to create and update its tables.
- A running Kafka broker reachable from the application. Provision the `orders` topic and the `orders.order.DLT` dead-letter topic. Give the dead-letter topic at least as many partitions as `orders` because the error handler preserves the original partition number.
- The Auth Service RSA public key in X.509 PEM format, and a valid JWT with the `TRADER` role for HTTP requests. Put the key at `keys/public.pem` or set `JWT_PUBLIC_KEY_PATH` to its location, such as `file:/path/to/public.pem`.

The application loads the public key from disk and validates JWTs locally. Use a token issued by the Auth Service for the configured key. See the [REST API authentication requirements](rest-api.md#authentication).

## Configure and start

Use the `dev` profile for local runs. Set the environment variables in the shell or your IDE run configuration before starting the service. If you keep values in a local `.env` file, load them into the process environment first. [Example environment file](../.env.example)

| Variable | Local configuration |
| --- | --- |
| `DB_USERNAME` | Required PostgreSQL user. |
| `DB_PASSWORD` | Required PostgreSQL password. |
| `DB_URL` | Defaults to `jdbc:postgresql://localhost:5432/tradebrim_order`. |
| `KAFKA_BOOTSTRAP_SERVERS` | Defaults to `localhost:9092`. |
| `JWT_PUBLIC_KEY_PATH` | Defaults to `file:keys/public.pem`, relative to the application working directory. |
| `SERVER_PORT` | Defaults to `8080`. Set it if another local service uses that port. |

PowerShell:

```powershell
$env:DB_USERNAME = 'order_dev'
$env:DB_PASSWORD = '<your-local-database-password>'
$env:SPRING_PROFILES_ACTIVE = 'dev'
.\mvnw.cmd spring-boot:run
```

macOS or Linux:

```bash
export DB_USERNAME='order_dev'
export DB_PASSWORD='<your-local-database-password>'
export SPRING_PROFILES_ACTIVE=dev
./mvnw spring-boot:run
```

Replace the example credentials with those for your PostgreSQL instance. On startup, Liquibase applies pending migrations and Hibernate validates the resulting schema.

## Check the service

In a second terminal, set `ORDER_TOKEN` to a valid trader token. Use the configured port if you changed it.

PowerShell:

```powershell
curl.exe -i -H "Authorization: Bearer $env:ORDER_TOKEN" http://localhost:8080/api/orders
```

macOS or Linux:

```bash
curl -i -H "Authorization: Bearer $ORDER_TOKEN" http://localhost:8080/api/orders
```

Expect HTTP `200` with a page of the trader's orders. On an empty database, `content` is an empty array. An unauthenticated request returns `401`. To verify writes, follow the [create and retry examples](rest-api.md#create-an-order). A new order stays in `PENDING_APPROVAL` until the service processes a Portfolio decision.

| Symptom | Check |
| --- | --- |
| Startup fails during Liquibase initialization | Check `DB_URL`, credentials, and the database user's permissions. |
| Startup fails while loading the public key | Check `JWT_PUBLIC_KEY_PATH`, the working directory, and the key format. |
| HTTP `401` | Check the configured public key, token validity, and that `sub` contains the trader's UUID. |
| HTTP `403` | Check that the authenticated token contains the `TRADER` role. |
| Kafka connection errors or orders remain pending | Check broker reachability and topic setup. Check the creation and decision rows and both [connector tasks](../../docs/transactional-outbox.md#stalled-orders-and-recovery). |

See [Testing](testing.md) for running the existing tests and their infrastructure requirements.
