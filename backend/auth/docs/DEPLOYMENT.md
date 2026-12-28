# Deploy Auth Service with Docker

Run the commands from the auth service directory on a host with Docker. Create the `tradebrim_auth` database and a PostgreSQL user with permission to apply the Liquibase migrations. Use a PostgreSQL address reachable from the container. On Docker Desktop, use `host.docker.internal` for PostgreSQL running on the host. For PostgreSQL in another container, attach both containers to the same Docker network and use the database container's network name in `DB_URL`.

1. Generate or provision the RSA key pair as described in [Run locally](../README.md#run-locally). Place `private.pem` and `public.pem` in `keys/`. The container mounts this directory read-only and runs as UID and GID `10001`, which need permission to read the files.
2. Create `.env.docker` with the deployment settings. Replace the database host and credentials with the values for your deployment. Set the key paths to their locations inside the container.

   ```dotenv
   DB_URL=jdbc:postgresql://db.example.internal:5432/tradebrim_auth
   DB_USERNAME=auth_user
   DB_PASSWORD=replace_with_database_password
   JWT_PRIVATE_KEY_PATH=/run/keys/private.pem
   JWT_PUBLIC_KEY_PATH=/run/keys/public.pem
   ```

3. Build and start the container. The image defaults to the `prod` profile and port `8080`. The port mapping below makes the service available at `http://localhost:8080` on the Docker host. If PostgreSQL runs on a Docker network, add `--network <network-name>` before the image name.

   ```sh
   docker build -t tradebrim-auth:local .
   docker run -d --name tradebrim-auth --restart unless-stopped --env-file .env.docker --mount "type=bind,source=./keys,target=/run/keys,readonly" -p 127.0.0.1:8080:8080 tradebrim-auth:local
   docker logs -f tradebrim-auth
   ```

   After the startup logs show that the application is listening on port `8080`, follow [Try the auth flow](../README.md#try-the-auth-flow) with `$baseUrl` set to `http://localhost:8080`.
