# Local development

For downstream delivery, run the [Debezium relay](../../../docs/deployment.md#trading-event-delivery) against this service database and the same Kafka cluster. A standalone service can accumulate committed outbox rows while the relay is offline.

Run commands from `backend/execution`. Use JDK 21 or later and the included Maven Wrapper. For the `dev` profile, have a PostgreSQL database, a Kafka broker, and the public key for the Auth Service instance that issues your tokens. The key must be an RSA X.509 public key in PEM format, with a `BEGIN PUBLIC KEY` header.

## Database and broker

1. The [Compose stack](../../../docs/deployment.md#trading-event-delivery) provisions `tradebrim_execution`, Kafka and the Execution connector. For a host process using this stack, stop the containerized Execution instance so the two instances do not share approval traffic. Connect to PostgreSQL on `localhost:5432` and Kafka on `localhost:9092`. For a separate database, set `DB_URL` and grant the application permission to apply Liquibase migrations. The bundled connector reads only `tradebrim_execution` on the Compose PostgreSQL instance.
2. Provide a Kafka bootstrap address reachable from the service. Provision `orders`, `market-data`, `orders.execution.DLT`, and `market-data.execution.DLT` before starting. Each dead-letter topic needs at least as many partitions as its source. Use an isolated broker or development cluster when publishing sample records.
3. Use the public key matching your Auth Service's signing key. Execution verifies tokens locally and needs no live Auth Service connection at startup. [Auth Service key setup](../../auth/README.md)

## Profiles and environment variables

Activate `dev` explicitly for local development. The `prod` profile requires values for all five variables. Use `test` for the Testcontainers launcher and tests. It uses a bundled public key for startup.

| Variable | `dev` default | `prod` |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/tradebrim_execution` | Required JDBC URL |
| `DB_USERNAME` | Required | Required |
| `DB_PASSWORD` | Required | Required |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Required |
| `JWT_PUBLIC_KEY_PATH` | `file:keys/public.pem` | Required Spring resource location |

The base configuration sets the JWT issuer and audience and enables Liquibase and Hibernate schema validation. The app uses port `8080` by default. Set `SERVER_PORT=8084` when using the local gateway defaults. The example below assumes standalone port `8080`. [Base configuration](../src/main/resources/application.yaml)

PowerShell

```powershell
$env:DB_USERNAME = 'execution'
$env:DB_PASSWORD = '<local database password>'
$env:JWT_PUBLIC_KEY_PATH = 'file:keys/public.pem'
.\mvnw.cmd "-Dspring-boot.run.profiles=dev" spring-boot:run
```

macOS or Linux

```sh
export DB_USERNAME='execution'
export DB_PASSWORD='<local database password>'
export JWT_PUBLIC_KEY_PATH='file:keys/public.pem'
./mvnw -Dspring-boot.run.profiles=dev spring-boot:run
```

Use your database credentials and place the public key at the configured path or supply a different resource location. Check the startup logs for Liquibase completion, successful web server startup, and assignment to the Kafka consumer groups. With a matching trader token, `GET http://localhost:8080/api/trades` should return a page with the caller's trades. On a fresh database the page is empty. [REST API](rest-api.md)

## Testcontainers launcher

To start the service with disposable PostgreSQL and Kafka containers, run `TestExecutionApplication` from the test source set with the `test` profile. The launcher requires a running Docker-compatible container runtime. If you want to send events to this broker, use the mapped bootstrap address and the topic setup above. For automated checks, see [Testing](testing.md).
