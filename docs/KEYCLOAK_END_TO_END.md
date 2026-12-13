# Keycloak and Spring Boot: end-to-end setup

This guide explains the Keycloak authentication and authorization flow implemented by this Order Service. It covers local startup, realm/client/user setup, obtaining a token with Postman, calling protected APIs, and troubleshooting.

## 1. Architecture and request flow

Keycloak is the identity provider. It authenticates users and issues signed OAuth 2.0 / OpenID Connect tokens. The Spring Boot API is an OAuth2 Resource Server: it accepts access tokens and applies authorization rules to each request.

```text
User -> Postman -> Keycloak login
                   | returns access token
Postman -> Spring Boot API (Authorization: Bearer <access token>)
                   | validates signature, issuer, expiry, audience
                   | maps realm roles to Spring authorities
                   -> allow request or return 401 / 403
```

Authentication answers **who is the user?** Keycloak performs it when the user signs in. Authorization answers **what may the user do?** Spring Security checks the roles in the validated access token on each protected API request.

This project uses Authorization Code with PKCE. It does not use the old Keycloak Spring adapter, a custom JWT filter, or the password grant.

## 2. Requirements

- Java 17
- Maven 3.6 or later
- Docker Desktop with Docker Compose
- Postman (for browser-based PKCE login)

Open a terminal in the project directory:

```sh
cd /Users/maheshare/IdeaProjects/blind75/blind75/keycoack
```

Confirm the tools are available:

```sh
java -version
mvn -version
docker compose version
```

## 3. Start Keycloak and PostgreSQL

Start both containers:

```sh
docker compose up -d
```

Wait until PostgreSQL is healthy and Keycloak has finished starting:

```sh
docker compose ps
docker compose logs -f keycloak
```

Open <http://localhost:8080>. The local Admin Console credentials are:

| Setting | Value |
|---|---|
| Username | `admin` |
| Password | `admin-local` |

These development values and Keycloak's `start-dev` mode are for local development only.

### Realm import behavior

On startup, Compose mounts [`../keycloak/realm-ecommerce.json`](../keycloak/realm-ecommerce.json) into Keycloak and runs it with `--import-realm`. The import creates the `ecommerce` realm, realm roles, the `ecommerce-client`, the audience mapper, and two sample users.

Realm import is generally a first-start bootstrap. If a realm with that name already exists in the PostgreSQL data volume, editing the JSON file may not update the existing realm. Make later changes in the Admin Console, or deliberately recreate the local data volume when you are willing to erase its data:

```sh
docker compose down -v
docker compose up -d
```

The `-v` option deletes the local Keycloak database volume and all local Keycloak state.

## 4. Realm, roles, client, and sample users

The imported realm is named `ecommerce`.

### Realm roles

| Realm role | API permission |
|---|---|
| `USER` | Read orders and view profile |
| `ADMIN` | Read orders, view profile, and delete orders |

### OAuth client

The client ID is `ecommerce-client`. It is a **public client** for Postman, so it has no client secret. Standard Authorization Code flow is enabled, PKCE uses `S256`, and Direct Access Grants (password grant) are disabled. The registered callback is `https://oauth.pstmn.io/v1/callback`.

An audience mapper adds `order-service` to access tokens. The API requires this audience so that a token issued for some other service is not accepted here.

### Sample users

| Username | Local password | Realm role |
|---|---|---|
| `rajesh` | `user-local` | `USER` |
| `adminuser` | `admin-user-local` | `ADMIN` |

These are demonstration credentials only. Do not reuse them outside this local sample.

### Add a user manually

1. Sign into the Admin Console at <http://localhost:8080>.
2. Select the **ecommerce** realm.
3. Open **Users → Create new user**, enter the username and profile details, and save.
4. On the new user, open **Credentials → Set password**. Set the password and turn **Temporary** off if the user should not be forced to change it at first sign-in.
5. Open **Role mapping → Assign role**, select the realm role `USER` or `ADMIN`, and assign it.

The user must receive an appropriate realm role to pass the API authorization rules.

## 5. Start the Spring Boot API

In a second terminal, from the project directory, run:

```sh
mvn spring-boot:run
```

The resource server listens on port `8081`. Verify the public health route:

```sh
curl http://localhost:8081/public/health
```

Expected response:

```text
Order service is running
```

The app configuration is in [`src/main/resources/application.yml`](../src/main/resources/application.yml). It uses issuer `http://localhost:8080/realms/ecommerce` and requires audience `order-service`. Set `KEYCLOAK_ISSUER_URI` when Keycloak uses a different reachable issuer URL.

## 6. Configure Postman and obtain an access token

The repository also contains a Postman workspace resource under `postman/`. For standard Postman JSON import, use these ready-to-import files:

- [Collection JSON](../postman/export/Keycloak%20Order%20Service.postman_collection.json)
- [Local environment JSON](../postman/export/Keycloak%20Order%20Service%20-%20Local.postman_environment.json)

In Postman, click **Import → Files**, select both JSON files, and select the **Keycloak Order Service - Local** environment from the environment selector.

To get a token, use a request or collection Authorization tab:

1. Set **Type** to **OAuth 2.0**.
2. In **Configure New Token**, enter the following values:

| Postman field | Value |
|---|---|
| Token Name | `Keycloak Local` |
| Grant Type | `Authorization Code (With PKCE)` |
| Callback URL | `https://oauth.pstmn.io/v1/callback` |
| Auth URL | `http://localhost:8080/realms/ecommerce/protocol/openid-connect/auth` |
| Access Token URL | `http://localhost:8080/realms/ecommerce/protocol/openid-connect/token` |
| Client ID | `ecommerce-client` |
| Client Secret | Leave blank |
| Code Challenge Method | `SHA-256` / `S256` |
| Scope | `openid profile email` |

If Postman displays a **Client Authentication** option, choose **Send client credentials in body**. The client is public and has no secret.

3. Click **Get New Access Token**. A browser window opens to Keycloak. Sign in as `rajesh` / `user-local` for USER access, or `adminuser` / `admin-user-local` for ADMIN access.
4. Return to Postman and click **Use Token**.
5. For the provided collection's requests, put the token value in the collection variable named `access_token` if Postman did not populate that variable. To find it, open the collection menu **… → Edit → Variables**, set `access_token`'s value, and save. Do not include the word `Bearer` in the variable; the request adds that prefix.

The `/token` URL is an endpoint Postman calls using a form-encoded POST as part of the OAuth flow. Opening that URL directly in a browser does not fetch a token.

## 7. Call the API with the access token

Use the imported collection or send requests from Postman. The protected requests must include:

```http
Authorization: Bearer <access-token>
```

The collection-level bearer authorization reads the `access_token` variable. The environment provides `baseUrl=http://localhost:8081` and `orderId=101`.

| Request | Expected behavior |
|---|---|
| `GET {{baseUrl}}/public/health` | `200 OK`, no token required |
| `GET {{baseUrl}}/orders` | `200 OK` for USER or ADMIN |
| `GET {{baseUrl}}/profile` | `200 OK` for USER or ADMIN |
| `DELETE {{baseUrl}}/orders/{{orderId}}` | `200 OK` for ADMIN; `403 Forbidden` for USER |

You can verify behavior with curl after copying a token into `ACCESS_TOKEN` in your shell:

```sh
ACCESS_TOKEN='paste-your-access-token-here'
curl -i http://localhost:8081/orders \
  -H "Authorization: Bearer $ACCESS_TOKEN"
```

Expected status codes:

- **401 Unauthorized**: no token, expired token, invalid signature, wrong issuer, or wrong audience.
- **403 Forbidden**: the token is valid, but its user lacks the required role. For example, USER attempting to delete an order.

The controller returns sample order data. The delete endpoint only returns a message; it does not delete from a database.

## 8. What validates the token and enforces access

For each protected request, Spring Security's resource-server filter extracts the bearer token and validates its JWT signature using Keycloak's published signing keys. It also checks the issuer, token timestamps, and configured audience. Keycloak publishes OIDC discovery metadata here:

```text
http://localhost:8080/realms/ecommerce/.well-known/openid-configuration
```

The configuration uses `issuer-uri`, so Spring Security discovers the provider metadata and signing keys. The JWT includes Keycloak realm roles under a claim like:

```json
{
  "realm_access": {
    "roles": ["USER"]
  },
  "aud": ["order-service"]
}
```

`SecurityConfig` maps `realm_access.roles` to Spring Security authorities: `USER` becomes `ROLE_USER`, and `ADMIN` becomes `ROLE_ADMIN`. The HTTP authorization rules require those authorities for the routes shown above. No custom JWT filter is needed.

## 9. Authentication flow, step by step

1. Postman creates a PKCE verifier and derives an `S256` challenge.
2. Postman opens Keycloak's authorization endpoint with the client ID, callback URL, requested scopes, and challenge.
3. Keycloak authenticates the user and sends the browser back to the registered callback with a short-lived authorization code.
4. Postman sends the code and original verifier to Keycloak's token endpoint.
5. Keycloak verifies the code and PKCE verifier, then returns an access token and, depending on the requested scopes/session, refresh and ID tokens.
6. Postman sends the access token to the API as a Bearer token.
7. Spring Security validates it and applies the endpoint role rules.

The access token is a signed JWT, not an encrypted document. Do not put passwords or secrets in token claims, and do not share real access tokens.

## 10. Refresh and logout

When using Postman, it can retain the OAuth token and refresh it when the grant configuration provides a refresh token. Keycloak's refresh endpoint is:

```text
http://localhost:8080/realms/ecommerce/protocol/openid-connect/token
```

The refresh request uses `grant_type=refresh_token`, the `client_id`, and the current refresh token as form fields. Public clients do not send a client secret. Treat refresh tokens as credentials and never commit them to source control.

The logout endpoint is:

```text
http://localhost:8080/realms/ecommerce/protocol/openid-connect/logout
```

Logging out can end the Keycloak session and prevent future refreshes, but a self-contained access token may remain usable until it expires. This API validates access tokens locally and does not check a revocation list on every request.

## 11. Run the collection from the command line

Postman can be used to complete the interactive PKCE sign-in. For collection automation, install Node.js/npm and Newman, get a fresh token in Postman, and supply it to Newman:

```sh
npm install -g newman
newman run "postman/export/Keycloak Order Service.postman_collection.json" \
  -e "postman/export/Keycloak Order Service - Local.postman_environment.json" \
  --env-var "access_token=$ACCESS_TOKEN"
```

The token expires; complete a new authorization flow in Postman when Newman receives 401. Do not use the password grant for this client: `directAccessGrantsEnabled` is false by design, and the token endpoint returns `unauthorized_client` for `grant_type=password`.

## 12. Common problems

| Symptom | Likely cause and fix |
|---|---|
| Browser cannot open `localhost:8080` | Keycloak is stopped or still starting. Run `docker compose ps` and `docker compose logs -f keycloak`. |
| `localhost:8081` is unreachable | Start the Spring Boot app with `mvn spring-boot:run`; check that port 8081 is free. |
| Opening the token URL returns an error | The token endpoint expects an OAuth POST, not a browser GET. Use Postman's **Get New Access Token** flow. |
| `unauthorized_client` / `Client not allowed for direct access grants` | A password-grant request was sent. This public client disables password grant; use Authorization Code with PKCE. |
| Keycloak reports an invalid redirect URI | Ensure the client callback and Postman callback are exactly `https://oauth.pstmn.io/v1/callback`. |
| API returns 401 with a token | Check token expiry, issuer, audience (`order-service`), and that the token is an access token from the `ecommerce` realm. |
| API returns 403 on DELETE | Authenticate as a user with the `ADMIN` realm role. A valid USER token is expected to receive 403. |
| New realm JSON values do not appear | The realm already exists in the database volume. Change settings in the Admin Console or recreate the local volume with `docker compose down -v` (this erases local data). |

## 13. Stop local services

Stop containers but retain their database volume:

```sh
docker compose down
```

The Spring Boot process can be stopped with `Ctrl+C` in its terminal.

## 14. Production notes

This Compose setup is for local development. Before production, use HTTPS, secure generated credentials, production Keycloak startup and hostname/proxy settings, managed database secrets, durable backups, monitoring, and appropriate availability. Do not use the sample passwords or `start-dev` in production.
