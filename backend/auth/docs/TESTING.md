# Testing

Run `sh ./mvnw test` from the auth service directory, or `.\mvnw.cmd test` on Windows. The HTTP suite uses Docker to start PostgreSQL and Kafka through Testcontainers and applies the Liquibase schema to the test database. The `test` profile loads its own RSA key pair from `test_keys/`. Use the separate `keys/` directory for local development.

To run only the Mockito tests, use `sh ./mvnw -Dtest=AuthServiceTest,UserServiceTest test` or `.\mvnw.cmd '-Dtest=AuthServiceTest,UserServiceTest' test` on Windows. These tests run without Docker.

## HTTP integration tests

[AuthApplicationTests](../src/test/java/ivan/tradebrim/auth/AuthApplicationTests.java) sends requests to a running Spring Boot server with the real Spring Security filter chain.

The suite runs 41 cases. The count includes one case per parameterized invocation. Registration tests for missing or invalid fields also check that no user was created.

| What the tests cover | Cases | Why it matters |
|---|---:|---|
| Register, log in, then call `GET /users/me`. Check `201` for registration, `200` for login and profile retrieval, a stored hash that matches the password, the `Bearer` token type, the configured lifetime, and exactly `username`, `email`, and `fullName` in the profile. | 1 | Verifies that the full sign-in flow works and that the profile exposes only its public fields. |
| Register with a duplicate username or a duplicate email. | 2 | Each returns `409 Conflict` and preserves the original user's ID, profile fields, and password hash. |
| Omit or leave blank each of username, full name, email, and password. | 8 | Each returns `400 Bad Request`, covering both forms of missing required input. |
| Register with a malformed email. | 1 | Checks that an invalid email format returns `400`. |
| Register with a hyphen in the username or a username that starts with a digit. | 2 | Checks that both invalid username formats return `400`. |
| Register with usernames of 2 or 31 characters. | 2 | Checks that lengths just outside the supported range return `400`. |
| Register with usernames of 3 or 30 characters. | 2 | Checks that both supported username boundaries return `201`. |
| Register with full names of 2 or 65 characters. | 2 | Checks that names just outside the supported range return `400`. |
| Register with an 11-character password, a 73-byte ASCII password, a 37-character password that uses 74 UTF-8 bytes, or passwords of 128 or 129 ASCII characters. | 5 | Checks that registration returns `400` for short or oversized passwords and enforces the byte limit on multibyte input. |
| Register and log in with passwords of 12 or 72 ASCII characters. | 2 | Checks that both supported password boundaries work through registration and login. |
| Log in with a blank username or password. | 2 | Checks that each invalid request returns `400`. |
| Send malformed JSON to `POST /auth/register` or `POST /auth/login`. | 2 | Checks that request parsing errors return `400` through the HTTP error handling. |
| Request `GET /error` directly without credentials. | 1 | Checks that the internal error-dispatch rule still leaves direct requests subject to authentication and returns `401`. |
| Log in with the wrong password for an existing user and with an unknown username. | 1 | Both return `401` with the same error body, so the response cannot distinguish between those cases. |
| Request `/users/me` without a token, with a malformed token, with an expired token, or with a token signed by a different key. | 1 | Checks all four rejection paths in one test. Each returns `401`. |
| Request `/users/me` with tokens that have the same valid signing key, expiry, and audience but different issuers. | 1 | The expected issuer returns `200` and the wrong issuer returns `401`, isolating issuer validation. |
| Request `/users/me` with otherwise valid tokens that have the expected audience, a different audience, or no audience claim. | 1 | The expected audience returns `200`. A different or missing audience returns `401`. |
| Log in with correct credentials for an inactive account. | 1 | Checks that login returns `401` without an access token. |
| Reuse a token after deactivating the account. | 1 | Checks that `/users/me` returns `401` for an account that became inactive after login. |
| Reuse a token after deleting the account. | 1 | Checks that `/users/me` returns `404 Not Found` for an account that no longer exists. |
| Submit concurrent registrations sharing a username, then repeat with a shared email. | 2 | Checks that each pair produces one `201`, one `409`, and only one persisted user. |

## Mockito unit tests

[AuthServiceTest](../src/test/java/ivan/tradebrim/auth/service/AuthServiceTest.java) runs five cases with mocks for the repository, password encoder, authentication manager, and token service.

| What the tests cover | Cases | Why it matters |
|---|---:|---|
| Simulate `uk_users_username` and `uk_users_email` violations from `saveAndFlush` after both pre-checks pass. | 2 | Guarantees that the database conflict branch maps each constraint to its corresponding duplicate exception. |
| Find an existing username during the registration pre-check. | 1 | Checks for `UsernameAlreadyExistsException` and verifies that hashing and saving are skipped. |
| Find an existing email during the registration pre-check. | 1 | Checks for `EmailAlreadyExistsException` and verifies that hashing and saving are skipped. |
| Authentication throws `BadCredentialsException`. | 1 | Checks that the service raises `UnauthorizedException` and never calls the token service. |

[UserServiceTest](../src/test/java/ivan/tradebrim/auth/service/UserServiceTest.java) runs nine cases with a mocked user repository. Each outcome is tested for email, username, and ID lookups.

| What the tests cover | Cases | Why it matters |
|---|---:|---|
| Look up an active user by email, username, or ID. | 3 | Checks that every lookup returns the expected username, email, and full name in a `UserResponse`. |
| Look up a missing user by email, username, or ID. | 3 | Checks that each lookup raises its matching exception (`EmailNotFoundException`, `UsernameNotFoundException`, or `UserIdNotFoundException`) and includes the requested value. |
| Look up an inactive user by email, username, or ID. | 3 | Checks that each lookup raises `UserNotActiveException`. |
