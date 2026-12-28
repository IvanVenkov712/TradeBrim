# Deploy TradeBrim with Docker Compose

Run commands from the repository root on a single host with Docker Engine running Linux containers, Compose v2 with --wait support, and OpenSSL. The [Compose file](../docker-compose.yml) builds and starts the web app, gateway, five backend services, PostgreSQL, and Kafka. Open `http://localhost:3000` (override the host port with `FRONTEND_PORT`). Nginx serves the app and forwards `/api` requests to `gateway:8080` on the Compose network.

## Prepare the host

Reserve TCP 3000 for the web app and 8080 for the gateway. Both host ports are published on all interfaces by default. PostgreSQL and Kafka bind to loopback on 5432 and 9092. For public deployment, restrict access to the gateway and serve the frontend over HTTPS. The browser order ticket requires a secure context, which also includes localhost.

For a fresh installation, copy the template as `.env`. Keep an existing `.env` when upgrading.

~~~sh
cp .env.example .env
~~~

PowerShell:

~~~powershell
Copy-Item .env.example .env
~~~

Set DB_USERNAME to a dedicated PostgreSQL username and DB_PASSWORD to a strong secret. Set the following values for container networking.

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

Auth needs read access to both files as UID 10001. Gateway, order, portfolio and execution mount the public key read-only. Replacing the pair invalidates previously issued tokens.

## Start the stack

~~~sh
docker compose config --quiet
docker compose up -d --build --wait --wait-timeout 240
docker compose ps -a
~~~

PostgreSQL runs [init.sql](../docker/postgres/init.sql) on first initialization of an empty data directory. Auth waits for PostgreSQL. Order, portfolio and execution wait for both PostgreSQL and Kafka. Market data waits for Kafka and uses prices.csv packaged in its image. The gateway starts after its five upstream containers have started. PostgreSQL, Kafka, and the frontend have Compose health checks. Use the checks below to verify the API services and quote feed.

## Verify the deployment

Expect healthy infrastructure and running application containers. Check the four database names and Kafka connectivity.

~~~powershell
docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d postgres -c "\l"'
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:29092 --list
docker compose logs --tail 100 market-data-service execution-service
~~~

Look for tradebrim_auth, tradebrim_order, tradebrim_portfolio and tradebrim_execution. Open `http://localhost:3000` and follow the [browser trading walkthrough](../README.md#try-a-trading-session). For an API check, use the [auth API](../backend/auth/docs/API.md) at the same origin to register and sign in, then set `$token` to the returned access token in PowerShell.

~~~powershell
Invoke-RestMethod http://localhost:3000/api/users/me -Headers @{Authorization = "Bearer $token"}
Invoke-RestMethod http://localhost:3000/api/market/assets -Headers @{Authorization = "Bearer $token"}
~~~

Expect the logged-in user's profile and a market snapshot. Quotes appear after the first publish and remain visible when the CSV replay completes. Use the [gateway route reference](../backend/gateway/docs/ROUTING.md) to check orders, portfolios, and trades.

## Troubleshooting

Use docker compose logs --tail 150 followed by the failing service name. For a gateway 5xx, check the target service's startup logs. For JWT errors, check the mounted key pair and file permissions. For missing databases, inspect the existing volume and compare the database list with init.sql. Changing .env credentials alone cannot update an initialized PostgreSQL role.

## Update, recover and stop

Record the current Git revision and image IDs with git rev-parse HEAD and docker compose images. Back up the databases, Kafka data, keys and .env before upgrading. Keep the same Compose project name so the deployment reuses its volumes. Check out the target revision, review configuration and schema changes, then repeat startup and verification. Rebuild `market-data-service` when changing `prices.csv`. A restart replays the file, but retained Portfolio and Execution databases still ignore price updates at older or equal source timestamps.

To roll back, restore the previous revision and configuration and repeat startup with compatible data. If schema or event changes are incompatible, restore a consistent pre-upgrade backup first. Preserve previous images for reproducibility because postgres:latest and build base tags can change.

Use docker compose stop to pause and docker compose start to resume. Docker compose down removes containers and the project network while retaining postgres_data and kafka-data. Adding -v deletes both volumes.
