# Deploy the gateway with Docker

Run the commands from `backend/gateway` on a machine with Docker. The gateway image builds the application with the Maven Wrapper and Java 21. The container uses the `prod` Spring profile by default and listens on port `8080`.

## Build the image

```sh
docker build -t tradebrim-gateway .
```

## Configure the network and public key

Use the Docker network shared by the upstream services. The commands below use `tradebrim` as the network name. Substitute the actual network name for an existing deployment. If you are setting up a new Docker network, create it with `docker network create tradebrim` and attach the upstream containers to it.

The gateway's `prod` profile defaults to `auth-service`, `order-service`, `portfolio-service`, and `execution-service` on port `8080`. Use container names or network aliases for those hostnames. The Auth Service's own `prod` profile listens on `8081`, so the examples set `AUTH_SERVICE_URL=http://auth-service:8081`. Adjust that value if your Auth Service uses a different hostname or port. The [configuration reference](CONFIGURATION.md) lists the environment variables for the other upstreams.

Locate the public key for the key pair used by the Auth Service to sign JWTs. The examples use the path in the [Auth Service setup](../../auth/README.md#run-locally). Replace the source path if your deployment stores the key elsewhere. The bind mount makes the key available to the gateway at `/keys/public.pem` with read-only access. Keep the signing private key with the Auth Service.

## Start the container

PowerShell:

```powershell
$publicKey = (Resolve-Path '..\auth\keys\public.pem').Path
docker run -d --name tradebrim-gateway --restart unless-stopped `
  --network tradebrim -p 8080:8080 `
  -e AUTH_SERVICE_URL=http://auth-service:8081 `
  --mount "type=bind,source=$publicKey,target=/keys/public.pem,readonly" `
  tradebrim-gateway
```

macOS or Linux:

```sh
public_key="$(cd ../auth/keys && pwd)/public.pem"
docker run -d --name tradebrim-gateway --restart unless-stopped \
  --network tradebrim -p 8080:8080 \
  -e AUTH_SERVICE_URL=http://auth-service:8081 \
  --mount "type=bind,source=$public_key,target=/keys/public.pem,readonly" \
  tradebrim-gateway
```

## Verify the deployment

```sh
docker logs tradebrim-gateway
curl -i http://localhost:8080/api/users/me
```

Use `curl.exe` in Windows PowerShell. The request should return `401 Unauthorized` without a token. To verify that the gateway can reach the Auth Service and accept its tokens, run the [auth smoke test](ROUTING.md#try-the-auth-flow).
