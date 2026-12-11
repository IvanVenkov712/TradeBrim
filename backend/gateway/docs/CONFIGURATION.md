# Gateway configuration and testing

Select a Spring profile with `SPRING_PROFILES_ACTIVE` and use environment variables to override its defaults. The base configuration is in [application.yaml](../src/main/resources/application.yaml).

| Environment variable | `dev` default | `prod` default | Purpose |
| --- | --- | --- | --- |
| `SERVER_PORT` | `8080` | `8080` | Gateway HTTP listener |
| `AUTH_SERVICE_URL` | `http://localhost:8081` | `http://auth-service:8080` | Auth Service base URL |
| `ORDER_SERVICE_URL` | Required | Required | Order service base URL |
| `PORTFOLIO_SERVICE_URL` | `http://localhost:8082` | `http://portfolio-service:8080` | Portfolio service base URL |
| `JWT_PUBLIC_KEY_LOCATION` | `file:./keys/dev-public.pem` | `file:/keys/public.pem` | RSA public key used to verify access tokens |

With no profile active, supply all three upstream URLs and the key location. The `dev` profile enables DEBUG logging for Spring Cloud Gateway and Spring Security. The `prod` profile sets root logging to INFO. Its upstream hostnames and key path must resolve from the gateway process.

## JWT public key

Use the X.509 SubjectPublicKeyInfo PEM file from the same key pair the Auth Service uses to sign tokens. Its header is `-----BEGIN PUBLIC KEY-----`. Use a Spring resource location such as `file:../auth/keys/public.pem` or `file:/keys/public.pem`. Relative filesystem paths resolve from the gateway's working directory. The checked-in `keys/public.pem` is separate from the `dev` default, so set the location explicitly when running locally. Keep the signing private key with the Auth Service.

## Run the context test

The existing `GatewayApplicationTests` checks that the Spring application context starts. The sample URLs below satisfy route configuration while the test uses the bundled `src/test/resources/public.pem` fixture. No upstream processes are needed.

Run these commands from `backend/gateway` in a fresh shell. The test class does not activate the `test` profile. The explicit values also avoid the missing order URL and the mismatched key filename in `application-test.yaml`.

PowerShell:

```powershell
$env:AUTH_SERVICE_URL = 'http://localhost:9081'
$env:ORDER_SERVICE_URL = 'http://localhost:9083'
$env:PORTFOLIO_SERVICE_URL = 'http://localhost:9082'
$env:JWT_PUBLIC_KEY_LOCATION = 'classpath:public.pem'
.\mvnw.cmd test
```

macOS or Linux:

```sh
export AUTH_SERVICE_URL=http://localhost:9081
export ORDER_SERVICE_URL=http://localhost:9083
export PORTFOLIO_SERVICE_URL=http://localhost:9082
export JWT_PUBLIC_KEY_LOCATION=classpath:public.pem
sh ./mvnw test
```

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| Startup fails while binding routes | Confirm that each upstream URL is defined for the active profile and includes a scheme and host. Both `dev` and `prod` require an explicit `ORDER_SERVICE_URL`. |
| Startup fails while loading the key | Check the resource prefix, file permissions, and PEM format. For relative paths, check the directory from which the gateway is running. |
| A protected request returns `401 Unauthorized` | Check the bearer header, token expiration, and [JWT requirements](ROUTING.md#authentication). A token signed with a different key pair will fail verification. |
| A routed request fails to connect | Check that the selected upstream is listening and that its address is reachable from the gateway process. |
