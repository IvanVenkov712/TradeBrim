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

$null = Invoke-RestMethod -Method Post -Uri "$baseUrl/auth/register" `
    -ContentType 'application/json' -Body $registration

$credentials = @{ username = $username; password = $password } | ConvertTo-Json
$session = Invoke-RestMethod -Method Post -Uri "$baseUrl/auth/login" `
    -ContentType 'application/json' -Body $credentials

Invoke-RestMethod -Uri "$baseUrl/users/me" `
    -Headers @{ Authorization = "Bearer $($session.accessToken)" }
```

The `dev` profile serves [Swagger UI](http://localhost:8080/swagger-ui.html) and the [OpenAPI document](http://localhost:8080/v3/api-docs). Both are disabled in `prod`. The [Postman requests](postman/collections/auth/) cover the same flow. Set `json_web_token_01g0` to the `accessToken` returned by login before running the profile request.

## HTTP API

| Endpoint | Request | Success | Client errors |
| --- | --- | --- | --- |
| `POST /auth/register` | JSON with `username`, `email`, `fullName`, and `password` | `201 Created` with an empty body | `400` for invalid input or malformed JSON. `409` for a duplicate username or email. |
| `POST /auth/login` | JSON with `username` and `password` | `200 OK` with `accessToken`, `tokenType` (`Bearer`), and `expiresIn` in seconds | `400` for invalid input or malformed JSON. `401` for invalid credentials or an inactive account. |
| `GET /users/me` | `Authorization: Bearer <accessToken>` | `200 OK` with `username`, `email`, and `fullName` | `401` for a missing or invalid token or an inactive account. `404` if the account no longer exists. |

All registration fields are required. The username must be 3–30 characters, start with an ASCII letter, and contain only ASCII letters, digits, or underscores. The full name must be 3–64 characters. The email must be valid and at most 255 characters. The password must be at least 12 characters and at most 72 UTF-8 bytes. The service stores a BCrypt hash and creates the account as an active `TRADER`.

Access tokens use `RS256`, with `trade_brim` as the issuer and the username as the subject. They expire after 1,200 seconds by default. Configure the lifetime with `app.jwt.expiration-seconds`. The API issues a new token when the client signs in again.

## Tests and known issues

- [Testing](docs/TESTING.md) explains how to run the unit and HTTP integration tests.
- [Known issues](docs/ISSUES.md) tracks current limitations.
