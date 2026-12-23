# Portfolio REST API

Send an `Authorization: Bearer <token>` header to the portfolio endpoints. The service expects an Auth Service JWT with issuer `tradebrim-auth-service`, audience `tradebrim-api`, a UUID subject, and the `TRADER` role in the `role` claim. The subject identifies the portfolio owner.

| Method and path | Result |
| --- | --- |
| `POST /portfolios/create` | Creates a portfolio with the supplied name and starting USD balance. |
| `GET /portfolios/all` | Lists the authenticated user's portfolios. |
| `GET /portfolios/{portfolioId}` | Returns a portfolio owned by the authenticated user. |
| `GET /portfolios/{portfolioId}/positions` | Lists positions in an owned portfolio. |
| `GET /portfolios/{portfolioId}/positions/{asset}` | Returns the position for the specified asset in an owned portfolio. |

The create endpoint accepts JSON such as `{"name":"Practice Portfolio","initialCash":1000.00}`. Names must be 3 to 50 characters long and may contain letters A–Z (either case), digits, spaces, underscores, and hyphens. Initial cash must be positive. Portfolio responses expose total cash and reserved cash. Position responses expose total quantity.

| Response | Fields |
| --- | --- |
| Portfolio | `id`, `userId`, `name`, `cash`, `reservedCash` |
| Position | `id`, `portfolioId`, `asset`, `quantity` |

An unknown portfolio ID or a portfolio owned by another user returns `404 Not Found`. A missing position in an owned portfolio also returns `404 Not Found`. A portfolio name already in use by the authenticated user returns `409 Conflict`.

See the [trading policies](trading-policies.md#balances-and-reservations) for how available cash and asset quantities are calculated.
