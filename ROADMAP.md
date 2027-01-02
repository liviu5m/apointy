# Apointy Roadmap — to 90+/100

Goal: raise the project rating to 90 or more out of 100.
This roadmap replaces the old phases 1–7 (all done) and the old feature list (`NEW_FEATURES.txt`, deleted).
Work one phase at a time. Do not start the next phase until the check of the current phase passes.

## Where we are today

Phases 1–7 from the old roadmap are done:

| Phase | Proof |
|---|---|
| 1 — No double booking | partial unique index + `409` + `DoubleBookingTest` |
| 2 — Idempotency | `idempotency_key` table + `IdempotencyTest` |
| 3 — Migrations | Flyway V1–V6, `ddl-auto: validate` |
| 4 — Never lose an email | outbox + `processed_event` + `OutboxRetryTest` |
| 5 — Payment | Stripe test mode, webhook guard, hold, refund, `PaymentWebhookTest`, `CancelFreesSlotTest` |
| 6 — Proof and tests | README flow picture, 7 tests in booking-service |
| 7 — AI suggestions | `POST /api/ai/message` with tools, golden set 32/36, p95 ~14 s |

Auth work in progress (new JWT system):
- Access + refresh tokens. Refresh token is single use and rotates. Hash stored in DB.
- Family id per login. Reuse detection done: old token replay revokes the whole family and returns 401.
- Logout revokes and clears the cookie. Password reset revokes all user tokens in one transaction.
- V2 migration matches the entity. `ddl-auto: validate` in user-service.

## Score card (estimated)

| Area | Weight | Now | After |
|---|---:|---:|---:|
| Core features (booking, payment, AI, auth) | 25 | 20 | 23 |
| Reliability (idempotency, outbox, locks, transactions) | 15 | 15 | 15 |
| Tests and CI | 20 | 4 | 19 |
| Security and auth depth | 15 | 8 | 14 |
| API quality (validation, errors, docs) | 10 | 4 | 9 |
| Observability | 5 | 0 | 4 |
| Frontend and UX | 5 | 3 | 4 |
| Docs and demo | 5 | 3 | 5 |
| **Total** | **100** | **~57** | **~93** |

The biggest gains are in tests, auth hardening, API errors, observability and docs.
Do not add new big features until Phase 12 is done.

---

## Phase 8 — Finish auth hardening

Goal: the token system is safe under attack and does not leak data.

1. **Cleanup job.** `@Scheduled` once a day in user-service.
   - Delete refresh rows where `expiresAt` is older than 7 days.
   - Add `@EnableScheduling`.
   - Do not delete fresh rows: they are needed for reuse detection.
2. **Secure codes.** Use `SecureRandom`, not `Random`.
   - Store the 6-digit codes as a hash in the DB.
   - Add a tries counter on `User` for signup and reset codes. Max 5 tries, then the code dies.
   - Reset the counter when a new code is sent.
3. **Rate limit.** Use Bucket4j in memory for one instance.
   - Limit `/login`, `/refresh`, `/password-email`, `/password-code`.
   - Return `429` with a short message when the limit is hit.
4. **No leaks in logs.** Remove `System.out.println(user)` in `processOAuthPostLogin`. A user object contains the password hash and codes.
5. **Booking schema check.** Change `booking-service` `ddl-auto` from `update` to `validate`. Make sure the migrations cover the full schema.
6. **Cookie on expiry.** Clear the refresh cookie on every `/refresh` 401, including the expired branch.
7. **Email enumeration (optional, small).** `/password-email` should always return 200, even when the email is unknown.

Check of this phase:
- Send the same old refresh token twice. The second call returns 401 and the family is dead. A second login (other family) still works.
- 6 wrong reset codes lock the code.
- 20 fast `/login` calls return `429` after the limit.
- Booking-service starts with `validate`.
- User-service and booking-service start clean.

## Phase 9 — Real tests for user-service

Goal: every auth rule has a test against a real Postgres and real Flyway.
Today user-service has one context test. Booking-service has seven. Copy that pattern.

Add `AbstractIntegrationTest` in `user-service/src/test/java/com/apointy/auth_service/`:
- Testcontainers Postgres 16.
- `@MockitoBean RabbitTemplate` (no real broker needed).
- `eureka.client.enabled=false`, SSL off for RabbitMQ.
- `@AutoConfigureMockMvc` for HTTP tests.

Tests to write (one class `RefreshFlowTest`, plus small classes):
1. Context starts with `ddl-auto=validate` and Flyway. This proves the table matches the entity.
2. Login: one row, hash not raw token, cookie set.
3. Refresh: new cookie, old row revoked, same family, one active row.
4. Reuse: old token replay returns 401; the newest family row is revoked; other family stays active.
5. Expired token: 401.
6. Logout: revokes, clears cookie, still 200 with no cookie.
7. Password reset: all active tokens of that user revoked; other users untouched.
8. Wrong or missing reset code: 400, not 500.
9. Rate limit returns 429.

Also add one small test each for gateway and notification-service (JWT filter adds `X-User-Id`; `processed_event` skips duplicates).
Target: at least 20 tests total across the repo.

Check of this phase:
- `cd user-service && sh mvnw test` passes.
- `cd booking-service && sh mvnw clean test` passes.
- A deliberate break (for example wrong familyId) makes a test fail.

## Phase 10 — API quality

Goal: every endpoint has clean input and clean errors.

1. **Bean validation everywhere.**
   - `@Valid` on login, verify, resend, password-email, password-code, password-reset, google-sync, and all booking DTOs.
   - `LoginUserDto`: `@Email`, `@NotBlank`. Password DTOs: size 8–72, one letter and one digit (same rule as signup).
   - Return `400` with field errors in JSON.
2. **One error shape (RFC 7807).** In every service `GlobalExceptionHandler` returns `ProblemDetail`:
   - fields: `type`, `title`, `status`, `detail`, `instance`.
   - correct status codes: 400 validation, 401 auth, 403 role, 404 not found, 409 conflict, 429 rate limit, 500 server.
   - no stack traces or SQL details in the body.
3. **Typed exceptions.** Replace `throw new RuntimeException("...")` with small classes: `NotFoundException`, `ConflictException`, `BadRequestException`. Map each to a status.
4. **No entity in responses.** Always return a DTO. Check booking responses too.
5. **OpenAPI.** Add springdoc to gateway or each service, expose `/swagger-ui` and `/v3/api-docs` for demo.

Check of this phase:
- Post an empty login body: 400 with a JSON problem, not a stack trace.
- Unknown user login returns 401 with the same shape.
- Double booking still returns 409 with the same shape.
- Swagger page lists the main endpoints.

## Phase 11 — CI and observability

Goal: a push proves the project works, and the services can be watched.

1. **Fix `.github/workflows/ci.yml`.** It is an incomplete stub today.
   - Jobs: `user-service`, `booking-service`, `gateway`, `notification-service`, `frontend`.
   - Steps: Java 21, Maven wrapper `test` (Testcontainers works on GitHub runners), Node, `npm ci`, `npm run build` (or `tsc -b`).
   - Cache Maven and npm.
2. **Actuator.** Add `spring-boot-starter-actuator` to gateway and all services.
   - Expose `health,info,metrics`. Restrict others.
   - Docker compose healthchecks use `/actuator/health` where possible.
3. **Correlation id.** Gateway makes `X-Request-Id` (or takes one), passes it down. Put it in MDC. Log pattern shows it.
4. **Structured logs.** JSON log lines in prod profile. No secrets, no tokens, no passwords.
5. **Docker images.** Multi-stage Dockerfiles if not already in compose. Check images are small and run as non-root.

Check of this phase:
- Push to main shows 5 green jobs.
- `GET /actuator/health` works on each service.
- One request through gateway shows the same request id in gateway and booking logs.

## Phase 12 — Frontend polish and safety

Goal: the UI handles failures and feels finished.

1. **Global 401 handling.** If refresh fails, clear the access token and go to `/auth/login` (one place in `client.ts`).
2. **Error states.** Every page that loads data has: loading state, empty state, error state with retry.
3. **Error boundary.** One React error boundary around routes.
4. **Form validation.** Same rules on the client as the server (password length, email, required fields). Show field errors, not only toasts.
5. **Accessibility.** Labels on inputs, `alt` on images, focus outline, keyboard use for modals and the queue.
6. **Responsive check.** Dashboard, booking wizard, owner queue at 375 px, 768 px, 1280 px.
7. **Lint and typecheck.** Add `npm run lint` and `npm run typecheck` (if missing) and make CI run them.

Check of this phase:
- Kill user-service and try the app: clear error, no white screen.
- Delete the refresh cookie in devtools and refresh: clean redirect to login.
- `npm run lint` and `npm run typecheck` pass.

## Phase 13 — Load and numbers

Goal: show real numbers, not claims.

1. **Measure bookings per second.** Small script with `k6` or `hey` on booking-service (with `Idempotency-Key` per request). Write conditions: host, DB location, pool size.
2. **Email delay p95.** Query `outbox_event.created_at` and `processed_event.processed_at` on ~100 bookings. Write the p95.
3. **AI numbers.** Keep the existing golden set score and p95. Add cost per 1,000 requests if missing.
4. **Indexes.** Check the slow queries: appointments by owner/user and date, services by business, refresh token by user/family/hash. Add what is missing in a migration.
5. **Pagination.** Add `Pageable` to appointment and service lists. Cap page size.

Check of this phase:
- `scripts/` or `README` has the load script and its output.
- `README` has a numbers table with method and conditions.
- P95 email delay is a measured value.

## Phase 14 — Docs and demo polish

Goal: someone can understand and run the project in 5 minutes.

1. **README top section.** One sentence what Apointy is, one architecture picture, live/run link or local steps, feature list with the real limits.
2. **Test evidence table.** Count of tests per service, what each critical test proves, last known result.
3. **Run book.** `docker compose up -d`, frontend `npm run dev`, required env variable names (no values), how to seed a demo owner and services.
4. **Security notes.** Short list: JWT rotation with reuse detection, password reset revokes sessions, rate limits, secrets in `.env`, payment webhook guard.
5. **Known limits section.** Honest: single instance rate limit (memory), refresh expiry 1 hour, AI latency, no 2FA yet.
6. **Demo script.** 5-minute flow: login → book → pay test card → see email/outbox → owner queue → AI suggestion.
7. **Remove dead files and code.** `Untitled`, unused DTOs imports, old comments, `.project` if not needed.

Check of this phase:
- A new person can clone, set env names, run compose and finish the demo script without asking a question.
- README numbers match the repo and the tests.

---

---

# Learning track — Phase 15 and up

These phases come after Phase 14. They are for learning. Each one teaches a real skill and fits the project. Do them in this order. Do not skip a check.

## Phase 15 — Refresh races and device sessions

Goal: two tabs never log the user out, and users can see and revoke their sessions.

What you learn: race conditions, grace windows, session management, `familyId` in real use.

1. **Grace period.** If a token was revoked less than 10 seconds ago, do not revoke the family. Return 401 without killing the family, so the other tab can retry. Or return the same new token (needs `replaced_by` column in a new migration).
2. **Device sessions.** Add `user_agent` and `ip` to the refresh row (new migration). Group active rows by `familyId`.
3. **Endpoints.** `GET /auth/sessions` lists active sessions. `DELETE /auth/sessions/{familyId}` revokes one family. Revoke only the caller's own rows.
4. **Frontend.** A "Sessions" page in settings with a Logout button per device.

Check: two parallel refresh calls with the same cookie do not kill the session. Sessions list shows each login. Revoking one device leaves the others active.

## Phase 16 — Two-factor login (TOTP)

Goal: a user can turn on a 6-digit code app (Google Authenticator) for login.

What you learn: RFC 6238 TOTP, QR codes, secret storage, recovery codes, replay protection.

1. Add a TOTP library, for example `dev.samstevens.totp`.
2. New table `user_totp`: user id, encrypted secret, enabled flag. New table `recovery_code`: user id, hash, used flag.
3. Endpoints: `POST /auth/2fa/setup` (returns QR + secret), `POST /auth/2fa/enable` (checks one code), `POST /auth/2fa/disable` (needs password), `POST /auth/2fa/verify` (login step 2).
4. Login flow: password ok → short-lived step token (5 min) instead of access + refresh → code ok → normal tokens.
5. Recovery codes: 8 single-use codes, hashed, shown once.
6. Reject a code that was used in the last 30 seconds.
7. Rate limit `/auth/2fa/verify`.

Check: enable 2FA with a phone or desktop app, log in with code, use one recovery code, replay the same code fails, disable needs password.

## Phase 17 — Redis for shared state

Goal: user-service can run as 2 or more instances with the same behavior.

What you learn: Redis, TTL, atomic counters, distributed state, cache invalidation.

1. Add Redis to `docker-compose.yml` and `spring-boot-starter-data-redis`.
2. Move rate limits to Redis (Bucket4j Redis). Same limits across instances.
3. Move the refresh grace-window state or the whole refresh token store to Redis with TTL. Pick one and write down why.
4. Cache read-heavy data: service list and categories in booking-service with `@Cacheable`. Evict on update or delete. This is the hard part.
5. Run 2 user-service instances in compose and test login, refresh and rate limit across both.

Check: 20 fast logins spread over both instances still hit 429 at the same total. Cache returns old data only until eviction; a test proves refresh after update.

## Phase 18 — Event sourcing and CQRS (small scope)

Goal: appointment status history is an event log, and a read model is built from it.

What you learn: event sourcing, projections, replay, eventual consistency. Do it on one entity only.

1. New table `appointment_event`: id, appointment id, type, payload, version, created_at.
2. Every status change (`PENDING_PAYMENT`, `CONFIRMED`, `CANCELLED`, `COMPLETED`) appends one row. The current appointment state comes from replay.
3. Build a read table `appointment_summary` (customer name, service, status, date) from the events with a projector.
4. Endpoint `GET /api/appointments/{id}/history` returns the timeline.
5. Add a replay command that rebuilds `appointment_summary`. Keep the old table until tests pass.
6. Do not use it for payments. Keep payments as they are.

Check: every booking and cancel shows all events in order. Delete `appointment_summary` and replay rebuilds it exactly. A test proves a duplicate event does not double-apply.

## Phase 19 — GraphQL on the gateway or booking-service

Goal: the booking page fetches services, categories and slots in one request.

What you learn: schema design, resolvers, N+1 problem, DataLoader, when REST is better.

1. Add Spring GraphQL to booking-service (or one BFF service).
2. Schema: `services(filter)`, `categories`, `slots(serviceId, date)`, `myAppointments`.
3. Solve N+1 with a batch loader. Keep REST endpoints next to it for payments and webhooks.
4. Record before and after: number of HTTP calls on the booking page (3 calls → 1).
5. Write down when GraphQL is not worth it.

Check: one query returns the full booking page data. The N+1 test shows a fixed number of database queries when services grow.

## Phase 20 — Kafka for one event flow

Goal: learn Kafka without rewriting the whole broker setup.

What you learn: topics, partitions, consumer groups, offsets, replay, why ordering matters.

1. Add Kafka (Kraft mode) to compose. Keep RabbitMQ for other flows.
2. Move one flow to Kafka: booking confirmed events into `booking-events` topic, notification-service consumes.
3. Key by appointment id so events of one booking stay in order.
4. Consumer group for notification. Commit offsets after the email is saved (at-least-once) + keep `processed_event`.
5. Add a replay script that re-reads the topic from offset 0 and confirm duplicates are skipped.
6. Write a short compare in README: RabbitMQ vs Kafka for this project.

Check: stop notification-service, book, start it, email sends once. Replay topic, no second email. No lost events.

## Phase 21 — Kubernetes basics

Goal: run the full stack locally on Kubernetes and learn the objects.

What you learn: Pods, Deployments, Services, ConfigMap, Secret, probes, Ingress, Helm basics.

1. Use `kind` or `minikube`. Build images locally and load them.
2. One Deployment + Service per app service. Postgres, RabbitMQ (and Redis/Kafka if kept) can run in-cluster for the exercise.
3. ConfigMap for non-secret config, Secret for keys. No secrets in yaml files in git.
4. Readiness and liveness probes on `/actuator/health`.
5. Gateway via Ingress or NodePort. HPA on booking-service.
6. Write the yaml in `k8s/` and a deploy script. Delete it or keep it clean.

Check: `kubectl get pods` shows all ready. Kill a pod, it restarts and traffic keeps working. Scale booking-service to 2 replicas, booking still works.

## Phase 22 — AI depth: evaluation, caching, cost

Goal: make the AI feature better with proof, not more chat.

What you learn: retrieval, prompt caching, evaluation, guardrails, cost control.

1. Grow the golden set from 36 to 60 cases. Add tricky ones: ambiguous time, two services fit, no free slot.
2. Add a retrieval step: embed service descriptions in Postgres (`pgvector`) and find the best services before the prompt. Measure the score change.
3. Cache repeated suggestions for the same free-slot snapshot (short TTL). Show hit rate and cost drop.
4. Add a hard timeout and one fallback: if the model is slow or down, return "no suggestion, use the normal book flow".
5. Add a cost guard: max tokens per call, daily spend limit.
6. Update the README table: score before and after, p95 latency, cost per 1,000 requests, cache hit rate.

Check: golden set score goes up or stays with lower cost. Timeout test returns the fallback, not a 500. README table updated.

## Phase 23 — Mobile app

Goal: a real mobile client for the customer flow, reusing the same API.

What you learn: mobile build, secure token storage, navigation, push notifications, release builds.

1. Pick one: React Native (Expo) with TypeScript, or a PWA first. Expo is the fastest if you know React. A PWA is smaller but teaches less.
2. Screens: login, services list, slot picker, confirm, my appointments.
3. Tokens: access token in memory. Refresh token in secure storage (Keychain / Keystore), never AsyncStorage.
4. Push notifications for appointment status (Expo push or FCM). Register device token in user-service.
5. Handle 401 with refresh once, same as web. Offline: show last appointments from cache.
6. Build an installable release (APK) and test on a device or emulator.

Check: book, pay (test) and see status update on the phone. Kill and reopen the app: session stays. Access token expiry refreshes without logout.

## Rules

- One phase at a time. Finish the check before the next phase.
- Every change that fixes a bug gets a test in the same change when possible.
- No secrets in git. No `System.out.println` in main code.
- Every claim in README has a test, a command or a measured number behind it.
