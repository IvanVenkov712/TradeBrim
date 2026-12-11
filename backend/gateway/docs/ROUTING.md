# Routing and authentication

The gateway matches requests by path and forwards them to the configured upstream. Each upstream receives the original path and query string. The upstream defines the supported methods, payloads, and response formats.

| Route ID | Gateway path patterns | Upstream setting | Gateway access |
| --- | --- | --- | --- |
| `auth-service` | `/auth/**`, `/users/**` | `AUTH_SERVICE_URL` | Anonymous access for `POST /auth/register` and `POST /auth/login`. Bearer token required for other requests. |
| `order-service` | `/orders/**` | `ORDER_SERVICE_URL` | Bearer token required |
| `portfolio-service` | `/portfolios/**` | `PORTFOLIO_SERVICE_URL` | Bearer token required |

For example, with the local auth URL, `GET http://localhost:8080/users/me` goes to `http://localhost:8081/users/me` after authentication. The [Auth Service API reference](../../auth/docs/API.md) documents the request and response bodies.

## Authentication

Send the `accessToken` returned by login as `Authorization: Bearer <accessToken>`. The gateway verifies the RSA signature and token timestamps, checks that the issuer is `tradebrim-auth-service`, and requires `tradebrim-api` in the audience. Configure the matching [public key](CONFIGURATION.md#jwt-public-key) when starting the gateway.

The gateway applies the same authentication requirement to every path outside the two public POST endpoints, including `/actuator/health`. It applies no route-specific role checks.

## Try the auth flow

With the Auth Service and gateway running, verify that an anonymous profile request returns `401 Unauthorized`:

```sh
curl -i http://localhost:8080/users/me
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

$null = Invoke-RestMethod -Method Post -Uri "$gatewayUrl/auth/register" `
    -ContentType 'application/json' -Body $registration

$credentials = @{ username = $username; password = $password } | ConvertTo-Json
$session = Invoke-RestMethod -Method Post -Uri "$gatewayUrl/auth/login" `
    -ContentType 'application/json' -Body $credentials

Invoke-RestMethod -Uri "$gatewayUrl/users/me" `
    -Headers @{ Authorization = "Bearer $($session.accessToken)" }
```

The last request should return the profile for the generated username.
