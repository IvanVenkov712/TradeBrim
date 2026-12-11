# TradeBrim Gateway

The gateway is the HTTP entry point for TradeBrim's auth, order, and portfolio services. It routes requests with Spring Cloud Gateway WebFlux and validates JWT access tokens issued by the [Auth Service](../auth/README.md).

## Run locally

Use JDK 21 and run the commands below from `backend/gateway`. The project includes the Maven Wrapper.

1. Follow the [Auth Service setup](../auth/README.md#run-locally) to generate its RSA keys and start it. Set `SERVER_PORT=8081` in the auth process so the gateway can use port `8080`.
2. Set `ORDER_SERVICE_URL` to the order service's base URL. The example uses port `8083`. The `dev` profile points to the portfolio service on port `8082`. Start each upstream before trying its routes. The auth flow only needs the Auth Service running.
3. Start the gateway with the Auth Service's public key. If you generated it at a different location, update `JWT_PUBLIC_KEY_LOCATION`.

PowerShell:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:ORDER_SERVICE_URL = 'http://localhost:8083'
$env:JWT_PUBLIC_KEY_LOCATION = 'file:../auth/keys/public.pem'
.\mvnw.cmd spring-boot:run
```

macOS or Linux:

```sh
export SPRING_PROFILES_ACTIVE=dev
export ORDER_SERVICE_URL=http://localhost:8083
export JWT_PUBLIC_KEY_LOCATION=file:../auth/keys/public.pem
sh ./mvnw spring-boot:run
```

The gateway listens at `http://localhost:8080`. Use the [auth smoke test](docs/ROUTING.md#try-the-auth-flow) to check registration, login, and an authenticated request through the gateway.

## Documentation

- [Routing and authentication](docs/ROUTING.md) covers path mappings, JWT requirements, and the auth smoke test.
- [Configuration and testing](docs/CONFIGURATION.md) covers profile defaults, key locations, the Maven test, and troubleshooting.
