# Routing and authentication

The gateway matches requests by path and forwards them to the configured upstream. Each upstream receives the original path and query string. The upstream defines the supported methods, payloads, and response formats.

| Route ID | Gateway path patterns | Upstream setting | Gateway access |
| --- | --- | --- | --- |
| `auth-service` | `/api/auth/**`, `/api/users/**` | `AUTH_SERVICE_URL` | Anonymous access for `POST /api/auth/register` and `POST /api/auth/login`. Bearer token required for other requests. |
| `order-service` | `/api/orders/**` | `ORDER_SERVICE_URL` | Bearer token required |
| `portfolio-service` | `/api/portfolios/**` | `PORTFOLIO_SERVICE_URL` | Bearer token required |
| `market-data-service` | `/api/market/**` | `MARKET_DATA_SERVICE_URL` | Bearer token required |
| `execution-service` | `/api/trades/**` | `EXECUTION_SERVICE_URL` | Bearer token required |
| `realtime-service` | `/ws` | `REALTIME_SERVICE_URL` | Public GET upgrade. Realtime authenticates the STOMP connection. |

For example, with the local auth URL, `GET http://localhost:8080/api/users/me` goes to `http://localhost:8081/api/users/me` after authentication. The [Auth Service API reference](../../auth/docs/API.md) documents the request and response bodies.

See the [market quote API](../../market_data/README.md#quote-api) for market data reads and the [trade API](../../execution/docs/rest-api.md) for recorded fills.

## Authentication

Use the [shared bearer token rules](../../docs/system-rules.md#identity-and-access) and configure the matching [public key](CONFIGURATION.md#jwt-public-key) when starting the gateway.

The gateway permits registration and login by POST and the WebSocket handshake at `GET /ws`. Every other request, including `/actuator/health`, requires a bearer token. The gateway applies no route-specific role checks.

For WebSocket clients, send `Authorization: Bearer <accessToken>` in the STOMP `CONNECT` frame. Wait for `CONNECTED` before subscribing. See the [Realtime destinations and payloads](../../realtime/README.md#event-routing).

## Try the auth flow

With the Auth Service and gateway running, verify that an anonymous profile request returns `401 Unauthorized`:

```sh
curl -i http://localhost:8080/api/users/me
```

In Windows PowerShell, use `curl.exe` for the preceding command. Then use PowerShell to register a fresh local account, sign in, and fetch its profile through the gateway:

```powershell
$gatewayUrl = 'http://localhost:8080'
$username = 'demo_' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$password = 'local-demo-password'
$registration = @{
    username = $username
    email = "$username@example.com"
    fullName = 'Demo Trader'
    password = $password
} | ConvertTo-Json

$null = Invoke-RestMethod -Method Post -Uri "$gatewayUrl/api/auth/register" `
    -ContentType 'application/json' -Body $registration

$credentials = @{ username = $username; password = $password } | ConvertTo-Json
$session = Invoke-RestMethod -Method Post -Uri "$gatewayUrl/api/auth/login" `
    -ContentType 'application/json' -Body $credentials

Invoke-RestMethod -Uri "$gatewayUrl/api/users/me" `
    -Headers @{ Authorization = "Bearer $($session.accessToken)" }
```

The last request should return the profile for the generated username.
