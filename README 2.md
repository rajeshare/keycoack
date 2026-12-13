# Keycloak secured Order Service

For the full end-to-end guide—including the setup, authentication and authorization flows, Postman, user administration, API behavior, and troubleshooting—see [`docs/KEYCLOAK_END_TO_END.md`](docs/KEYCLOAK_END_TO_END.md).

For the local Jenkins pull request pipeline, see [`docs/JENKINS_LOCAL_CI.md`](docs/JENKINS_LOCAL_CI.md). The Jenkinsfile is at `Jenkinsfile` in this module; the Multibranch Pipeline Script Path is `blind75/keycoack/Jenkinsfile` from the repository root.

This module is a Spring Boot 3 resource server. Keycloak authenticates users and issues JWTs; Spring Security validates the signature, issuer, expiry and `order-service` audience, then maps Keycloak realm roles to Spring Security roles.

## Start locally

From this directory, start Keycloak and PostgreSQL:

```sh
docker compose up -d
```

Keycloak imports [`keycloak/realm-ecommerce.json`](keycloak/realm-ecommerce.json) on its first start. The local admin login defaults to `admin` / `admin-local` at <http://localhost:8080>. Sample users are `rajesh` / `user-local` (USER) and `adminuser` / `admin-user-local` (ADMIN). These credentials and `start-dev` are for local development only.

Run the API:

```sh
mvn spring-boot:run
```

The API listens on port 8081.

## Routes

| Route | Access |
| --- | --- |
| `GET /public/health` | Public |
| `GET /orders` | USER or ADMIN |
| `DELETE /orders/{id}` | ADMIN |
| `GET /profile` | USER or ADMIN |

Example public check:

```sh
curl http://localhost:8081/public/health
```

Without a bearer token, protected routes return 401. A valid USER token can read orders; deleting with it returns 403. The controller uses sample data and the delete route does not persist changes.

## Get a token with Postman

Import `postman/keycloak-order-service.postman_collection.json` and `postman/keycloak-local.postman_environment.json` into Postman. Select the local environment. The collection contains health, list orders, profile and delete requests. The protected requests use the collection-level Bearer token (`{{access_token}}`). Configure OAuth below and use the returned access token; if Postman does not populate the collection variable automatically, copy the access token into the `access_token` collection variable.

Configure OAuth 2.0 Authorization Code (With PKCE):

- Auth URL: `http://localhost:8080/realms/ecommerce/protocol/openid-connect/auth`
- Access Token URL: `http://localhost:8080/realms/ecommerce/protocol/openid-connect/token`
- Client ID: `ecommerce-client`
- Callback URL: `https://oauth.pstmn.io/v1/callback`
- Code challenge method: SHA-256
- Scope: `openid profile email`

Use `rajesh` / `user-local` or `adminuser` / `admin-user-local`, then send the access token as `Authorization: Bearer <token>` to the API. Keycloak's refresh and logout endpoints are available at `/realms/ecommerce/protocol/openid-connect/token` and `/realms/ecommerce/protocol/openid-connect/logout` respectively.

## Configuration

The issuer defaults to `http://localhost:8080/realms/ecommerce`. Override it with `KEYCLOAK_ISSUER_URI` when the service runs outside the local host environment. Keep issuer and audience configuration aligned with the actual token claims.
