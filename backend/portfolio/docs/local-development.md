# Local development

For downstream delivery, run the [Debezium relay](../../../docs/deployment.md#trading-event-delivery) against this service database and the same Kafka cluster. A standalone service can accumulate committed outbox rows while the relay is offline.

Use Java 21 and the Maven wrapper from this directory. Start PostgreSQL and Kafka, create a database for Portfolio, and use the public key from the TradeBrim Auth Service that issues your local tokens.

| Setting | Local configuration |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | Set to `dev` for the local Kafka and JWT defaults. |
| `SPRING_DATASOURCE_URL` | JDBC URL for the Portfolio database, for example `jdbc:postgresql://localhost:5432/portfolio`. |
| `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | Credentials for that database. |
| `KAFKA_BOOTSTRAP_SERVERS` | Defaults to `localhost:9092` under `dev`. |
| `PUBLIC_KEY_PATH` | Defaults to `file:keys/public.pem` under `dev`. Set it to the Spring resource location of your Auth Service public key if it lives elsewhere. |

Run `./mvnw spring-boot:run` on macOS or Linux, or `.\mvnw.cmd spring-boot:run` in PowerShell. Liquibase applies the database migrations at startup. The `prod` profile requires explicit values for `KAFKA_BOOTSTRAP_SERVERS` and `PUBLIC_KEY_PATH`. See [Spring Boot externalized configuration](https://docs.spring.io/spring-boot/reference/features/external-config.html).

Run `./mvnw test` or `.\mvnw.cmd test` for the regular development suite. For the integration suite, start a Docker-compatible runtime and configure the `dev` profile and public key as above for the application startup test. Testcontainers provides PostgreSQL and Kafka as needed. [Testing commands](testing.md#running-the-tests) В· [Testcontainers runtime requirements](https://java.testcontainers.org/supported_docker_environment/)

The main [application configuration](../src/main/resources/application.yaml) defines the Kafka contracts and order settings. See [pom.xml](../pom.xml) for the module's installed dependency versions.
