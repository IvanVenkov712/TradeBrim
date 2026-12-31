# Docker deployment

Run the PowerShell commands from `backend/market_data` with Docker configured for Linux containers. The image uses Python 3.13 and runs as UID and GID `10001`. The service publishes to Kafka and serves the [quote API](../README.md#quote-api) on container port 8085. Keep it on the gateway's Docker network. A host port mapping is optional for direct local checks.

## Build and configure

```powershell
docker build --pull -t tradebrim/market-data:local .
```

Provision the `market-data` topic and use a Docker network that can reach the Kafka bootstrap address and every broker address returned by Kafka's advertised listeners. The examples use an existing network called `tradebrim` and a broker reachable as `kafka:9092`. Use `kafka:29092` for the broker in the root Compose stack. [Kafka event contract](../../docs/kafka-events.md#market-data)

Copy the application configuration to a deployment directory outside the repository. Keep the file readable by the container user.

```powershell
$deployDir = Join-Path $env:USERPROFILE 'tradebrim-market-data'
New-Item -ItemType Directory -Force $deployDir | Out-Null
Copy-Item config/application.yml $deployDir
```

Edit the copied `application.yml` and set `kafka.url` to the broker address reachable from the container, for example `kafka:9092`. The bundled `localhost:9092` points to the container itself. The environment variable `KAFKA_BOOTSTRAP_SERVERS` overrides `kafka.url` in Compose. The run commands mount the deployment directory read-only and use `CONFIG_DIR=/run/config` to load its `application.yml`.

## Run a CSV replay

Set `source: csv`. The image includes the entire `data/` directory. The default `csv.path` resolves to `/app/data/high-frequency.csv`. The bundled [replay clock](../README.md#csv-replay-clock) shifts timestamps to startup and runs at speed `1`. Use a positive `csv.replay-speed`. To use your own CSV, add a read-only bind mount for that file and set `csv.path` to its path inside the container.

```powershell
docker run -d --name market-data-replay --network tradebrim --env CONFIG_DIR=/run/config --mount "type=bind,source=$deployDir,target=/run/config,readonly" tradebrim/market-data:local
```

After the last row, the service stays up and serves the final quotes with status `completed`. For a standalone replay on the gateway's network, set `MARKET_DATA_SERVICE_URL=http://market-data-replay:8085` on the gateway. Each restart anchors the default replay to a new startup time. Portfolio and Execution retain their latest timestamp per asset and ignore earlier or equal updates. This can delay new prices after an accelerated replay or a restart with a fixed start time.

## Run the Yahoo Finance stream

Set `source: yf_websocket`, configure `csv.yfinance.tickers`, and allow outbound access to Yahoo Finance. A process restart policy handles process exits. If the feed disconnects while the HTTP server is still running, check its status and logs and restart the service after resolving the cause.

```powershell
docker run -d --name market-data --network tradebrim --restart unless-stopped --env CONFIG_DIR=/run/config --mount "type=bind,source=$deployDir,target=/run/config,readonly" tradebrim/market-data:local
```

## Verify and update

Run `docker logs --tail 100 market-data` for the live stream or `docker logs --tail 100 market-data-replay` for CSV replay. For CSV replay, check `GET /api/market/assets` through the gateway with a bearer token. The status should change to `completed` once the last row is processed. Use a Kafka consumer on `market-data` to confirm that new records arrive with the asset symbol as the key. Start the consumer before the producer to observe new records as they arrive.

To deploy a new live image, build or pull it, then run `docker stop market-data` and `docker rm market-data`. Repeat the live run command with the new image tag.
