# realback

Small Spring Boot API for the browser world prototype.

## Run

```powershell
mvn spring-boot:run
```

Defaults:

- API: `http://localhost:8090`
- Database: `jdbc:postgresql://localhost:55432/real`
- User/password: `postgres` / `postgres`

## First Endpoint

```http
GET /real_tiles?x=0&z=0&heading=90
```

Returns the current tile neighbourhood, one lookahead strip, reusable layouts, buildings, and building units.
