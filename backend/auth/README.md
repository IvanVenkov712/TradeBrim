# Auth Service

The Auth Service registers users, checks credentials, issues JWT access tokens, and returns the signed-in user's profile. It is part of the TradeBrim educational trading platform and uses Spring Boot, Spring Security, PostgreSQL, and Liquibase.

## Run locally

Use JDK 21, PostgreSQL, and OpenSSL. Run the commands from the auth service directory.

1. Create a PostgreSQL database named `tradebrim_auth` and a database user with permission to create tables in it. Liquibase applies the schema on startup.
2. Generate a local RSA key pair once. The private key uses PKCS#8 PEM and the public key uses X.509 SubjectPublicKeyInfo PEM. Keep the private key local. Git ignores PEM files under `keys/`.

   ```sh
   mkdir keys
   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/private.pem
   openssl pkey -in keys/private.pem -pubout -out keys/public.pem
   ```

3. Set the database credentials and start the service with the `dev` profile. Replace the example values with your database credentials. You can also set these variables in your IDE run configuration. See [`.env.example`](.env.example) for an example configuration.

   ```powershell
   $env:DB_USERNAME = 'your_database_user'
   $env:DB_PASSWORD = 'your_database_password'
   $env:SPRING_PROFILES_ACTIVE = 'dev'
   .\mvnw.cmd spring-boot:run
   ```

   On macOS or Linux:

   ```sh
   export DB_USERNAME='your_database_user'
   export DB_PASSWORD='your_database_password'
   export SPRING_PROFILES_ACTIVE=dev
   sh ./mvnw spring-boot:run
   ```

| Setting | `dev` | `prod` |
| --- | --- | --- |
| `DB_URL` | Defaults to `jdbc:postgresql://localhost:5432/tradebrim_auth` | Required |
| `DB_USERNAME`, `DB_PASSWORD` | Required | Required |
| `JWT_PRIVATE_KEY_PATH` | Defaults to `./keys/private.pem` | Required |
| `JWT_PUBLIC_KEY_PATH` | Defaults to `./keys/public.pem` | Required |
| `SERVER_PORT` | Defaults to `8080` | Defaults to `8081` |

Supply key paths as filesystem paths. The profile configuration adds the `file:` prefix. Relative paths resolve from the application's working directory.

## Try the auth flow

In a second PowerShell window, register a local account, sign in, and use the returned token to fetch the profile. The example creates a fresh username and email each time it runs.

```powershell
$baseUrl = 'http://localhost:8080'
$username = 'demo_' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$password = 'local-demo-password'

$registration = @{
    username = $username
    email = "$username@example.com"
    fullName = 'Demo Trader'
    password = $password
} | ConvertTo-Json

$null = Invoke-RestMethod -Method Post -Uri "$baseUrl/api/auth/register" `
    -ContentType 'application/json' -Body $registration

$credentials = @{ username = $username; password = $password } | ConvertTo-Json
$session = Invoke-RestMethod -Method Post -Uri "$baseUrl/api/auth/login" `
    -ContentType 'application/json' -Body $credentials

Invoke-RestMethod -Uri "$baseUrl/api/users/me" `
    -Headers @{ Authorization = "Bearer $($session.accessToken)" }
```

The `dev` profile serves [Swagger UI](http://localhost:8080/swagger-ui.html) and the [OpenAPI document](http://localhost:8080/v3/api-docs). Both are disabled in `prod`. The [Postman requests](postman/collections/auth/) cover the same flow. Set `json_web_token_01g0` to the `accessToken` returned by login before running the profile request.

## HTTP API

Register with `POST /api/auth/register`, get an access token with `POST /api/auth/login`, and send it as a bearer token to `GET /api/users/me`.

Access tokens are signed with `RS256`. The Auth Service requires the issuer `tradebrim-auth-service` and the audience `tradebrim-api`. The payload also contains the user ID (`sub`), role (`role`), issuance time (`iat`), and expiration time (`exp`). The default lifetime is 20 minutes. See the [API reference](docs/API.md) for request and response examples, validation rules, error codes, and the decoded JWT payload.

## Tests and known issues

- [Testing](docs/TESTING.md) explains how to run the unit and HTTP integration tests.
- [Known issues](docs/ISSUES.md) tracks current limitations.
