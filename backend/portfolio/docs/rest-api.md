# Portfolio REST API

Send an `Authorization: Bearer <token>` header to the portfolio endpoints. The service expects an Auth Service JWT with issuer `tradebrim-auth-service`, audience `tradebrim-api`, a UUID subject, and the `TRADER` role in the `role` claim. The subject identifies the portfolio owner.

| Method and path | Result |
| --- | --- |
| `POST /portfolios/create` | Creates a portfolio with the supplied name and starting USD balance and returns `200 OK` with the portfolio. |
| `GET /portfolios/all` | Lists the authenticated user's portfolios. |
| `GET /portfolios/{portfolioId}` | Returns a portfolio owned by the authenticated user. |
| `GET /portfolios/{portfolioId}/positions` | Lists positions in an owned portfolio. |
| `GET /portfolios/{portfolioId}/positions/{asset}` | Returns the position for the specified asset in an owned portfolio. |

The create endpoint accepts JSON such as `{"name":"Practice Portfolio","initialCash":1000.00}`. Names must be 3 to 50 characters long and may contain letters A–Z (either case), digits, spaces, underscores, and hyphens. Initial cash must be positive. Portfolio responses expose total cash and reserved cash. Position responses expose total quantity.

| Response | Fields |
| --- | --- |
| Portfolio | `id`, `userId`, `name`, `cash`, `reservedCash` |
| Position | `id`, `portfolioId`, `asset`, `quantity` |

| Status | When it is returned |
| --- | --- |
| `400 Bad Request` | The create request has a missing or invalid `name` or `initialCash`. |
| `401 Unauthorized` | The request has no bearer token. |
| `403 Forbidden` | The caller is authenticated but lacks the `TRADER` role. |
| `404 Not Found` | The portfolio ID is unknown, the portfolio belongs to another user, or the requested position is absent from an owned portfolio. |
| `409 Conflict` | The authenticated user already has a portfolio with the requested name. Different users can use the same name. |

See the [trading policies](trading-policies.md#balances-and-reservations) for how available cash and asset quantities are calculated.
