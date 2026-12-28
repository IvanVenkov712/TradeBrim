# Docker deployment

Run the PowerShell commands from `backend/market_data` with Docker configured for Linux containers. The image uses Python 3.13 and runs as UID and GID `10001`. The service publishes to Kafka and needs no inbound ports.

## Build and configure

```powershell
docker build --pull -t tradebrim/market-data:local .
```

Provision the `market-data` topic and use a Docker network that can reach the Kafka bootstrap address and every broker address returned by Kafka's advertised listeners. The examples use an existing network called `tradebrim` and a broker reachable as `kafka:9092`. [Kafka event contract](../../docs/kafka-events.md#market-data)

Copy the application configuration to a deployment directory outside the repository. Keep the file readable by the container user.

```powershell
$deployDir = Join-Path $env:USERPROFILE 'tradebrim-market-data'
New-Item -ItemType Directory -Force $deployDir | Out-Null
Copy-Item config/application.yml $deployDir
```

Edit the copied `application.yml` and set `kafka.url` to the broker address reachable from the container, for example `kafka:9092`. The bundled `localhost:9092` points to the container itself. The run commands mount the deployment directory read-only and use `CONFIG_DIR=/run/config` to load its `application.yml`.

## Run a CSV replay

Set `source: csv`. The image includes `data/prices.csv` at `/app/data/prices.csv`, so the default `csv.path` works. Set `csv.replay-speed` to a positive number. To use your own CSV, add a read-only bind mount for that file and set `csv.path` to its path inside the container.

```powershell
docker run --name market-data-replay --network tradebrim --env CONFIG_DIR=/run/config --mount "type=bind,source=$deployDir,target=/run/config,readonly" tradebrim/market-data:local
```

The container exits after it processes the last row. To replay again, remove the stopped container with `docker rm market-data-replay` and repeat the run command.

## Run the Yahoo Finance stream

Set `source: yf_websocket`, configure `csv.yfinance.tickers`, and allow outbound access to Yahoo Finance. Use a restart policy for the long-running stream.

```powershell
docker run -d --name market-data --network tradebrim --restart unless-stopped --env CONFIG_DIR=/run/config --mount "type=bind,source=$deployDir,target=/run/config,readonly" tradebrim/market-data:local
```

## Verify and update

Run `docker logs --tail 100 market-data` for the live stream or `docker logs --tail 100 market-data-replay` for CSV replay. For CSV replay, `docker inspect --format '{{.State.ExitCode}}' market-data-replay` should report `0` once the replay finishes. Use a Kafka consumer on `market-data` to confirm that new records arrive with the asset symbol as the key. Start the consumer before the producer to observe new records as they arrive.

To deploy a new live image, build or pull it, then run `docker stop market-data` and `docker rm market-data`. Repeat the live run command with the new image tag.
