# Realtime and WebSocket/STOMP connections

Realtime consumes Kafka events and forwards them as JSON to connected STOMP subscribers. The [browser client](../../frontend/src/realtime.ts) uses prices directly and refreshes order, trade and portfolio data through REST when it receives a private notification.

## Run locally

With Kafka running and Auth's public key at `backend/auth/keys/public.pem`, run this from `backend/realtime` in PowerShell with Java 21. The [development gateway](../gateway/src/main/resources/application-dev.yaml) expects port 8086. The service defaults to 8080, which the gateway itself uses locally.

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev" "-Dspring-boot.run.arguments=--server.port=8086 --app.jwt.public-key-path=file:../auth/keys/public.pem"
```

Check `http://localhost:8086/actuator/health`. The dev profile defaults to Kafka at `localhost:9092`, a key at `file:keys/public.pem` relative to the working directory and browser origin `http://localhost:5173`.

In [Compose](../../docker-compose.yml), the image activates `prod`. Compose supplies `KAFKA_BOOTSTRAP_SERVERS` and mounts Auth's key at `JWT_PUBLIC_KEY_PATH=file:/keys/public.pem`. Gateway forwards `/ws` to `ws://realtime-service:8080`. The allowed origin is `http://localhost:3000`. If the browser origin changes, set `APP_ALLOWED_ORIGINS` on Realtime to the exact scheme, host and port.

## Connect and subscribe

1. Open a native WebSocket at `/ws` on the frontend origin. [Vite](../../frontend/vite.config.ts) and [Nginx](../../frontend/nginx.conf) proxy the upgrade to Gateway. Use `ws://` over HTTP and `wss://` over HTTPS.
2. Send `Authorization: Bearer <access-token>` in the STOMP `CONNECT` or `STOMP` frame. HTTP upgrade success alone leaves authentication pending. Realtime validates the Auth JWT with issuer `tradebrim-auth-service` and audience `tradebrim-api`. The UUID subject identifies the user.
3. After `CONNECTED`, subscribe to the destinations below. Spring routes private messages to the matching user's sessions. Omit the user ID from subscription paths. All subscriptions require authentication. The [inbound rules](src/main/java/com/tradebrim/realtime/config/StompSecurityConfig.java) deny client `SEND` frames and other subscriptions.

Example using the frontend's `@stomp/stompjs` dependency and an existing access token. Register subscriptions inside `onConnect` so they return after reconnect.

```ts
import { Client } from '@stomp/stompjs'

export function connect(token: string, asset: string) {
  const url = new URL('/ws', location.href)
  url.protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
  const client = new Client({
    brokerURL: url.href,
    connectHeaders: { Authorization: 'Bearer ' + token },
    reconnectDelay: 2000,
    onConnect() {
      for (const path of ['/user/queue/orders', '/user/queue/portfolio', '/topic/prices/' + asset]) {
        client.subscribe(path, message => console.log(path, message.body))
      }
    },
  })
  client.activate()
  return () => client.deactivate()
}
```

Call the returned function on logout or before connecting with a replacement token.

## Event routing

| Kafka topic | Event | STOMP subscription | JSON fields |
| --- | --- | --- | --- |
| `market-data` | PriceUpdatedEvent | `/topic/prices/{asset}` | `asset`, `price`, `timestamp` |
| `orders` | OrderCreatedEvent, OrderApprovedEvent | `/user/queue/orders` | `eventId`, `order` |
| `orders` | OrderExecutedEvent | `/user/queue/orders` | `eventId`, `trade` |
| `orders` | OrderRejectedEvent | `/user/queue/orders` | `eventId`, `orderId`, `userId`, `rejectionReason` |
| `portfolio-events` | PortfolioCashShortfallDetectedEvent | `/user/queue/portfolio` | `eventId`, `portfolioId`, `userId`, `orderId`, `tradeId`, `cashBalance`, `shortfallAmount`, `currency` |

Use the exact asset identifier from the feed. For example, a message on `/topic/prices/AAPL` could look like this.

```json
{"asset":"AAPL","price":183.25,"timestamp":"2026-01-15T14:30:00Z"}
```

The [handlers](src/main/java/com/tradebrim/realtime/messaging/handler) forward each event directly. Kafka [type aliases](../docs/kafka-events.md) select the order and portfolio records during deserialization. Created and approved events share a JSON shape. Read `order.state` to distinguish them. The headerless market feed uses a fixed `PriceUpdatedEvent` type and consumer group `realtime-service-market-data`. Both private streams use `realtime-service`.

## Recovery and delivery

Spring's simple broker holds subscriptions in memory and provides no replay for disconnected clients. Instances sharing a Kafka group divide partitions, so an event can reach an instance that lacks the intended WebSocket session.

The browser retries after 2 seconds with exponential backoff up to 30 seconds. On each successful connection it refreshes orders, trades and portfolios. It remembers the last 1,000 private event IDs per token session to suppress duplicates. After an order event it refreshes affected queries immediately and again after 5 seconds because Order and Portfolio may still be processing the event.
