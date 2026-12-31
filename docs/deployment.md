# Deploy TradeBrim with Docker Compose

Run commands from the repository root on a single host with Docker Engine running Linux containers, Compose v2 with --wait support, and OpenSSL. The [Compose file](../docker-compose.yml) builds and starts the web app, gateway, six backend services, PostgreSQL, Kafka and Debezium Connect. Open `http://localhost:3000` (override the host port with `FRONTEND_PORT`). Nginx serves the app and forwards `/api` requests and `/ws` upgrades to `gateway:8080` on the Compose network.

## Prepare the host

Reserve TCP 3000 for the web app and 8080 for the gateway. Both host ports are published on all interfaces by default. PostgreSQL and Kafka bind to loopback on 5432 and 9092. Debezium Connect uses loopback port 8083. For public deployment, restrict access to the gateway and serve the frontend over HTTPS. The browser order ticket requires a secure context, which also includes localhost.

The [Realtime service](../backend/realtime/README.md#run-locally) accepts `http://localhost:3000` by default. When changing the browser origin, set `APP_ALLOWED_ORIGINS` under `realtime-service.environment` in a Compose override to the exact scheme, hostname and port.

For a fresh installation, copy the template as `.env`. Keep an existing `.env` when upgrading.

~~~sh
cp .env.example .env
~~~

PowerShell:

~~~powershell
Copy-Item .env.example .env
~~~

Set `DB_USERNAME` and `DB_PASSWORD` for PostgreSQL administration. Set separate `*_DB_USERNAME` and `*_DB_PASSWORD` pairs for `AUTH`, `ORDER`, `PORTFOLIO` and `EXECUTION`. Supply `DEBEZIUM_DB_PASSWORD` for the dedicated replication login. Set the following values for container networking.

~~~dotenv
DB_HOST=postgres
DB_PORT=5432
KAFKA_BOOTSTRAP_SERVERS=kafka:29092
~~~

Host tools connect to localhost:9092. Compose hardcodes that advertised address and ignores KAFKA_EXTERNAL_ADDRESS. Keep .env and private keys out of version control.

Provision the existing signing pair on redeploy. For a new installation only, generate a signing pair.

~~~sh
mkdir -p backend/auth/keys
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out backend/auth/keys/private.pem
openssl pkey -in backend/auth/keys/private.pem -pubout -out backend/auth/keys/public.pem
~~~

PowerShell:

~~~powershell
New-Item -ItemType Directory -Force backend/auth/keys
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out backend/auth/keys/private.pem
openssl pkey -in backend/auth/keys/private.pem -pubout -out backend/auth/keys/public.pem
~~~

Auth needs read access to both files as UID 10001. Gateway, Order, Portfolio, Execution and Realtime mount the public key read-only. Replacing the pair invalidates previously issued tokens.

## Start the stack

~~~sh
docker compose config --quiet
docker compose up -d --build --wait --wait-timeout 240
docker compose ps -a
~~~

The `postgres-init` job runs [init.sql](../docker/postgres/init.sql) after PostgreSQL becomes healthy. Auth waits for initialization. Order, Portfolio and Execution wait for initialization and Kafka, then apply their Liquibase migrations. Market Data and Realtime wait for Kafka. The [Market Data configuration](../backend/market_data/config/application.yml) replays `data/high-frequency.csv` at recorded speed with timestamps shifted to startup. The gateway waits for its five HTTP upstream containers. Realtime starts independently. PostgreSQL, Kafka, and the frontend have Compose health checks. Use the checks below to verify the API services and quote feed.

## Trading event delivery

Compose enables logical WAL. [Database provisioning](../docker/postgres/debezium.sql) configures publications and grants for existing tables and installs a trigger for tables created later by Liquibase. [outbox-ready](../debezium/wait-outbox.sh) waits up to 120 seconds across all three databases for publication membership and SELECT access. [debezium-init](../debezium/init.sh) registers the three configurations and checks each connector and its single task for `RUNNING`. The registration script has its own 120-second deadline shared across Connect startup, configuration and status checks. It prints failure traces and attempts one restart per failed connector including failed tasks. Both jobs should exit with code 0.

~~~sh
docker compose logs postgres-init outbox-ready debezium-init
for service in order portfolio execution; do
    curl -fsS "http://localhost:8083/connectors/$service/status"
done
~~~

The status commands use the Kafka Connect REST API on the host. A running task confirms startup. To verify delivery, [correlate a committed row with its Kafka record and downstream state](../backend/docs/transactional-outbox.md#local-verification).

If migrations exceed the wait window, inspect the application and initialization logs, correct the cause and rerun `docker compose up -d outbox-ready debezium-init`. For a pending order, follow the [outbox recovery steps](../backend/docs/transactional-outbox.md#stalled-orders-and-recovery). Include Connect offsets and logical replication state in recovery planning. Recreating connectors with missing offsets can replay retained events.

## Verify the stack

Expect healthy infrastructure and running application containers. Check the four database names and Kafka connectivity.

~~~powershell
docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d postgres -c "\l"'
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:29092 --list
docker compose logs --tail 100 market-data-service execution-service realtime-service
~~~

Look for tradebrim_auth, tradebrim_order, tradebrim_portfolio and tradebrim_execution. Open `http://localhost:3000` and follow the [browser trading walkthrough](../README.md#try-a-trading-session). For an API check, use the [auth API](../backend/auth/docs/API.md) at the same origin to register and sign in, then set `$token` to the returned access token in PowerShell.

~~~powershell
Invoke-RestMethod http://localhost:3000/api/users/me -Headers @{Authorization = "Bearer $token"}
Invoke-RestMethod http://localhost:3000/api/market/assets -Headers @{Authorization = "Bearer $token"}
~~~

Expect the logged-in user's profile and a market snapshot. Quotes appear after the first publish and remain visible when the CSV replay completes.

In the browser network inspector, open the `/ws` connection and check for a `CONNECTED` frame and order notifications during the walkthrough. For a failed handshake, check the browser origin and Realtime logs. For STOMP authentication errors, check the [connection headers](../backend/realtime/README.md#connect-and-subscribe). Use the [gateway route reference](../backend/gateway/docs/ROUTING.md) to check orders, portfolios, and trades.

## Troubleshooting

Use docker compose logs --tail 150 followed by the failing service name. For a gateway 5xx, check the target service's startup logs. For JWT errors, check the mounted key pair and file permissions. For missing databases, inspect the existing volume and compare the database list with init.sql. Changing .env credentials alone cannot update an initialized PostgreSQL role.

## Update, recover and stop

Record the current Git revision and image IDs with git rev-parse HEAD and docker compose images. Back up the databases, Kafka data, keys and .env before upgrading. Keep the same Compose project name so the deployment reuses its volumes. Check out the target revision, review configuration and schema changes, then repeat startup and verification. Rebuild `market-data-service` after changing its bundled CSV or configuration. Restarting starts a [new replay](../backend/market_data/README.md#csv-replay-clock). Portfolio and Execution accept only strictly newer timestamps per asset.

To roll back, restore the previous revision and configuration and repeat startup with compatible data. If schema or event changes are incompatible, restore a consistent pre-upgrade backup first. Preserve previous images for reproducibility because postgres:latest and build base tags can change.

Use docker compose stop to pause and docker compose start to resume. Docker compose down removes containers and the project network while retaining postgres_data and kafka-data. Adding -v deletes both volumes.
