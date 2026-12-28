# Auth Service API

The examples use the `dev` base URL `http://localhost:8081`. Use `Content-Type: application/json` for both POST requests. Registration and login are public. The profile endpoint requires a bearer token. See the [README](../README.md) for setup and a runnable walkthrough.

## `POST /api/auth/register`

Creates an active account with the `TRADER` role. The service stores a BCrypt password hash.

```json
{
  "username": "demo_trader",
  "email": "demo_trader@example.com",
  "fullName": "Demo Trader",
  "password": "local-demo-password"
}
```

All four fields must be nonblank strings.

| Field | Validation |
| --- | --- |
| `username` | 3–30 characters. Starts with an ASCII letter. The remaining characters can be ASCII letters, digits, or underscores. Must be unique. |
| `email` | Valid email format, up to 255 characters. Must be unique. |
| `fullName` | 3–64 characters. |
| `password` | At least 12 characters and at most 72 bytes when encoded as UTF-8. |

| Status | Response |
| --- | --- |
| `201 Created` | Empty body. Sign in with the new credentials to obtain a token. |
| `400 Bad Request` | The request body is malformed or fails validation. |
| `409 Conflict` | The username or email already exists. The plain-text response describes the conflict, for example `Username demo_trader already exists`. |

## `POST /api/auth/login`

Authenticates an account by username and password. Both fields must be nonblank strings.

```json
{
  "username": "demo_trader",
  "password": "local-demo-password"
}
```

A successful request returns `200 OK` with this JSON shape. The `accessToken` value below is a placeholder for the compact JWT. `expiresIn` is the token lifetime in seconds.

```json
{
  "accessToken": "<signed JWT>",
  "tokenType": "Bearer",
  "expiresIn": 1200
}
```

| Status | Response |
| --- | --- |
| `400 Bad Request` | The request body is malformed or a required field is missing or blank. |
| `401 Unauthorized` | The credentials are invalid or the account is inactive. An unknown username and a wrong password produce the same plain-text message, `Invalid username or password`. |
| `500 Internal Server Error` | The authentication service encountered an internal failure. An `AuthenticationServiceException` returns a plain-text message. |

## `GET /api/users/me`

Send the `accessToken` from login in the `Authorization` header. The service uses the JWT subject to look up the account and checks that it is still active.

```http
GET /api/users/me HTTP/1.1
Host: localhost:8081
Authorization: Bearer <accessToken>
```

A successful request returns `200 OK` with the current profile.

```json
{
  "username": "demo_trader",
  "email": "demo_trader@example.com",
  "fullName": "Demo Trader"
}
```

| Status | Response |
| --- | --- |
| `401 Unauthorized` | The bearer token is missing, malformed, expired, signed with a different key, issued by a different issuer, missing the required audience, or missing a valid UUID subject. This status also applies when the token is valid and the account is inactive. |
| `404 Not Found` | The token is valid, but its subject no longer resolves to an account. The plain-text response identifies the missing user ID. |

The security filter handles token failures and can return a `WWW-Authenticate` header. Account errors handled by the application return plain text. Clients should use the HTTP status to handle errors.

## JWT access token

The token consists of a header, a payload, and a signature. The header declares `alg: RS256`. The service signs with its configured RSA private key and verifies with the matching public key. The payload is readable by anyone holding the token.

The complete decoded payload for an example login is shown below.

```json
{
  "iss": "tradebrim-auth-service",
  "aud": "tradebrim-api",
  "sub": "8ca7b19c-adf2-4c7a-b158-a9f08f5b544a",
  "role": "TRADER",
  "iat": 1767225600,
  "exp": 1767226800
}
```

| Claim | Type | Meaning |
| --- | --- | --- |
| `iss` | String | Issuer. The service requires `tradebrim-auth-service`. |
| `aud` | String or array of strings | Intended recipients. The service requires the audience to include `tradebrim-api`. |
| `sub` | UUID string | Authenticated user's ID, used by `/api/users/me` to find the account. |
| `role` | String | Authenticated user's role. |
| `iat` | Number | Issuance time in Unix seconds. |
| `exp` | Number | Expiration time in Unix seconds. The service sets it to `iat` plus the configured token lifetime. |

The default lifetime is 1,200 seconds (20 minutes), set by `app.jwt.expiration-seconds`. To obtain a fresh token, sign in again with `POST /api/auth/login`.

Existing accounts receive UUIDs during migration. Sign in again to replace any token issued with a numeric user ID.
