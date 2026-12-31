# TradeBrim Gateway

The gateway proxies [Realtime](../realtime/README.md) WebSocket connections at `/ws` and serves as the HTTP entry point for TradeBrim's auth, order, portfolio, market data, and execution services. It routes requests with Spring Cloud Gateway WebFlux and validates JWT access tokens issued by the [Auth Service](../auth/README.md).

## Run locally

Use JDK 21 and run the commands below from `backend/gateway`. The project includes the Maven Wrapper.

1. Follow the [Auth Service setup](../auth/README.md#run-locally) to generate its RSA keys and start it. Set `SERVER_PORT=8081` in the auth process so the gateway can use port `8080`.
2. The `dev` profile defaults to local upstreams on ports `8081` for auth, `8082` for portfolios, `8083` for orders, `8084` for trades, `8085` for market quotes and `8086` for Realtime. Compose binds Debezium Connect to localhost port `8083`. If running Order alongside that broker stack, choose another Order port and set `ORDER_SERVICE_URL` accordingly. Override the corresponding [service URL](docs/CONFIGURATION.md) if an upstream runs at a different address. The auth flow only needs the Auth Service running.
3. Start the gateway with the Auth Service's public key. If you generated it at a different location, update `JWT_PUBLIC_KEY_LOCATION`.

PowerShell:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:JWT_PUBLIC_KEY_LOCATION = 'file:../auth/keys/public.pem'
.\mvnw.cmd spring-boot:run
```

macOS or Linux:

```sh
export SPRING_PROFILES_ACTIVE=dev
export JWT_PUBLIC_KEY_LOCATION=file:../auth/keys/public.pem
sh ./mvnw spring-boot:run
```

The gateway listens at `http://localhost:8080`. Use the [auth smoke test](docs/ROUTING.md#try-the-auth-flow) to check registration, login, and an authenticated request through the gateway.

## Documentation

- [Docker deployment](docs/DEPLOYMENT.md) covers building the image, mounting the Auth Service public key, and connecting the gateway to its upstream services.
- [Routing and authentication](docs/ROUTING.md) covers path mappings, JWT requirements, and the auth smoke test.
- [Configuration and testing](docs/CONFIGURATION.md) covers profile defaults, key locations, the Maven test, and troubleshooting.
