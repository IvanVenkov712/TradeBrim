# Deploy TradeBrim with Docker Compose

Run commands from the repository root on a single host with Docker Engine running Linux containers, Compose v2 with --wait support, and OpenSSL. Docker builds the Java and Python services. The [Compose file](../docker-compose.yml) deploys nine containers. Open http://localhost:3000 (override the host port with FRONTEND_PORT). Nginx serves the SPA and forwards /api requests to gateway:8080 on the Compose network.

## Prepare the host

Reserve TCP 8080 for the gateway. PostgreSQL and Kafka bind to loopback on 5432 and 9092. The gateway listens on all interfaces over HTTP. Restrict access to trusted clients and terminate TLS before exposing it publicly.

For a fresh installation, copy the template once in PowerShell. Keep an existing .env when upgrading.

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

Provision the existing signing pair on redeploy. For a new installation only, generate it once.

~~~powershell
New-Item -ItemType Directory -Force backend/auth/keys
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out backend/auth/keys/private.pem
openssl pkey -in backend/auth/keys/private.pem -pubout -out backend/auth/keys/public.pem
~~~

Auth needs read access to both files as UID 10001. Gateway, order, portfolio and execution mount the public key read-only. Replacing the pair invalidates previously issued tokens.

## Start the stack

~~~powershell
docker compose config --quiet
docker compose up -d --build --wait --wait-timeout 240
docker compose ps -a
~~~

PostgreSQL runs [init.sql](../docker/postgres/init.sql) on first initialization of an empty data directory. Auth waits for PostgreSQL. Order, portfolio and execution wait for both PostgreSQL and Kafka. Market data waits for Kafka and uses prices.csv packaged in its image. Gateway starts after the four HTTP services start. Only PostgreSQL and Kafka have Compose health checks.

## Verify the deployment

Expect healthy infrastructure and running application containers. Check the four database names and Kafka connectivity.

~~~powershell
docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d postgres -c "\l"'
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:29092 --list
docker compose logs --tail 100 market-data-service execution-service
~~~

Look for tradebrim_auth, tradebrim_order, tradebrim_portfolio and tradebrim_execution. Check logs for successful price publication and consumer startup. Follow the [auth API](../backend/auth/docs/API.md) through http://localhost:3000 to register and log in. Set $token to the returned access token in PowerShell.

~~~powershell
Invoke-RestMethod http://localhost:3000/api/users/me -Headers @{Authorization = "Bearer $token"}
~~~

Expect the logged-in user's profile. Gateway also routes /api/orders/** to order, /api/portfolios/** to portfolio and /api/trades/** to execution. Market data communicates through Kafka.

## Troubleshooting

Use docker compose logs --tail 150 followed by the failing service name. For a gateway 5xx, check the target service's startup logs. For JWT errors, check the mounted key pair and file permissions. For missing databases, inspect the existing volume and compare the database list with init.sql. Changing .env credentials alone cannot update an initialized PostgreSQL role.

## Update, recover and stop

Record the current Git revision and image IDs with git rev-parse HEAD and docker compose images. Back up the databases, Kafka data, keys and .env before upgrading. Keep the same Compose project name so the deployment reuses its volumes. Check out the target revision, review configuration and schema changes, then repeat startup and verification. Rebuild market-data-service when changing prices.csv.

To roll back, restore the previous revision and configuration and repeat startup with compatible data. If schema or event changes are incompatible, restore a consistent pre-upgrade backup first. Preserve previous images for reproducibility because postgres:latest and build base tags can change.

Use docker compose stop to pause and docker compose start to resume. Docker compose down removes containers and the project network while retaining postgres_data and kafka-data. Adding -v deletes both volumes.
