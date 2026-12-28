# Known issues

| Issue | Current behavior | Follow-up |
| --- | --- | --- |
| Auth endpoint throttling | The service does not throttle `POST /api/auth/register` or `POST /api/auth/login`. Both endpoints can trigger BCrypt work. | Verify that upstream rate limits cover both routes before exposing them publicly. |
| Email ownership | Registration activates the account immediately, without verifying the email address. A duplicate email returns `409`. | Verify ownership before treating an address as claimed and decide what the API should disclose about registered addresses. |
| Internal login errors | If authentication raises `AuthenticationServiceException`, the API returns its message in the `500` response. That message can contain persistence details. | Return a generic response and log the cause on the server. |
