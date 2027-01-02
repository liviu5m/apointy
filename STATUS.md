# Apointy — Project Status and Scoring Sheet

Purpose: one file that another AI can read to rank or score the project, and to update the score after each phase.
Snapshot date: 2027-01-02.
Roadmap: see `ROADMAP.md`.
Target: 90+/100 when Phase 14 is done.

---

## 1. Snapshot right now

| Item | Value |
|---|---|
| Repo state | Branch has uncommitted auth changes on top of commit `cba06f0` ("JWT system ongoing") |
| Services | gateway `8080`, eureka `8761`, user `8081`, booking `8082`, notification `8083`, frontend `5173` |
| Database | Hosted Postgres (Supabase), Flyway schema history per service |
| Broker | CloudAMQP (RabbitMQ over TLS) |
| Done phases | 1–7 (old roadmap) + refresh token rotation and reuse detection |
| Next phase | Phase 8 — Finish auth hardening |
| Current score (estimate) | **57/100** |
| Score after Phase 14 (estimate) | **93/100** |

Last verified facts:
- `user-service`: `ddl-auto: validate`, Flyway V1 + V2 (`refresh_token` table matches entity).
- `booking-service`: `ddl-auto: update` (gap), Flyway V1–V6.
- `notification-service`: `ddl-auto: validate`, Flyway enabled.
- No service has Actuator.
- `.github/workflows/ci.yml` is an incomplete stub.
- Tests: booking-service 7 tests (1 context + 6 integration), user-service 1 context test, gateway 1 context test, notification-service 1 context test. No frontend tests.
- Frontend: `npm run build` (`tsc -b && vite build`) and `npm run lint` (`eslint .`) exist; no test script, no frontend tests.

---

## 2. How to score this project (rubric for the ranking AI)

Give a score out of 100 by area. Judge from files, tests and commands, not from README claims alone.
If a claim has no test, command or measured number, score it at half at most.

| Area | Weight | 10/10 means |
|---|---:|---|
| Core features | 25 | Booking, services, categories, holidays, queue, payments, auth, email, AI suggestions all work end to end |
| Reliability | 15 | No double booking, idempotency keys, outbox with retry, payment webhook guard, refunds, correct transactions |
| Tests and CI | 20 | Every critical rule has an automated test on a real database; CI runs build + tests for all services and frontend on push |
| Security and auth depth | 15 | Refresh rotation + reuse detection, rate limits, hashed one-time codes with tries, hashed passwords, no token/secret leaks, rate limit and 2FA later |
| API quality | 10 | Validation on all input, one error shape (RFC 7807), correct status codes, DTO responses only, OpenAPI docs |
| Observability | 5 | Actuator health/metrics on all services, correlation ID through gateway and services, JSON logs |
| Frontend and UX | 5 | Loading/empty/error states, 401 redirect, error boundary, form validation, accessibility, responsive, lint + typecheck |
| Docs and demo | 5 | README explains, runs in 5 min, test evidence table, measured numbers, security notes, honest limits, demo script |

Scoring rule per area: `points = weight * (current_score / 10)`.
Round only the final total.

---

## 3. Current score — before Phase 8

| Area | Weight | Score /10 | Points | Why (evidence) |
|---|---:|---:|---:|---|
| Core features | 25 | 8 | 20 | Booking, services, holidays, queue, Stripe payments, email, AI `/api/ai/message`, JWT login + refresh with rotation; gaps: auth hardening, no 2FA, no device sessions |
| Reliability | 15 | 10 | 15 | Partial unique slot index, idempotency table + hash check, outbox + 1 s sender + `processed_event`, webhook duplicate guard, hold + cancel + refund; 6 integration tests in booking-service |
| Tests and CI | 20 | 2 | 4 | booking-service has 6 real integration tests (Testcontainers). user-service, gateway, notification have context tests only. CI file is a stub. No frontend tests. No user-service auth tests |
| Security and auth depth | 15 | 5 | 7.5 | Strong base: refresh rotation, reuse detection revokes family, logout, reset revokes tokens, hashed refresh tokens, cookies httpOnly+secure+sameSite, env secrets ignored by git. Missing: rate limit, `SecureRandom` + hashed codes + max tries, cleanup job, login validation, no log leaks |
| API quality | 10 | 4 | 4 | Signup uses `@Valid`; other DTOs mostly unvalidated. Errors are plain strings with 400 from one generic handler. No typed exceptions. No OpenAPI. User entity mostly avoided in auth responses |
| Observability | 5 | 0 | 0 | No Actuator, no correlation ID, `System.out.println` still in `AuthenticationService.processOAuthPostLogin` |
| Frontend and UX | 5 | 6 | 3 | Full customer and owner flows, role routes, toasts, booking wizard, queue, calendar, OTP inputs, AI chat widget, Stripe payment modal, React Query. Missing: global 401 redirect, error boundaries, error/empty state audit, client validation parity, accessibility pass, tests |
| Docs and demo | 5 | 6 | 3 | README is detailed, flow picture, roadmap, AI results; missing test evidence table, measured numbers (bookings/sec, email p95), run book, security notes, demo script |
| **Total** | **100** | — | **56.5 → 57** | Approximate |

---

## 4. Target score — after Phase 14

| Area | Weight | Target /10 | Target points | What raises it |
|---|---:|---:|---:|---|
| Core features | 25 | 9 | 22.5 | Auth hardened, full flows verified; still no 2FA / device sessions (Phase 15+) |
| Reliability | 15 | 10 | 15 | Already strong; booking `ddl-auto: validate` + pagination/index checks keep it |
| Tests and CI | 20 | 9.5 | 19 | 20+ tests across repo, user-service auth flow on Testcontainers, 5 green CI jobs |
| Security and auth depth | 15 | 9 | 13.5 | Rate limit, SecureRandom + hashed codes + max tries, cleanup job, no logs leak, cookie clearing; 2FA later |
| API quality | 10 | 9 | 9 | `@Valid` everywhere, ProblemDetail errors, typed exceptions, OpenAPI |
| Observability | 5 | 8 | 4 | Actuator health/metrics, correlation ID, JSON logs |
| Frontend and UX | 5 | 8 | 4 | 401 redirect, error/empty/loading states, error boundary, validation, a11y, lint/typecheck |
| Docs and demo | 5 | 10 | 5 | Run book, evidence table, measured numbers, security notes, limits, demo script |
| **Total** | **100** | — | **92.5 → 93** | Target: 90+ |

---

## 5. Phase status (stay on this until Phase 14)

| Phase | Name | Status | Score change | Proof to check |
|---|---|---|---:|---|
| 1 | No double booking | done | — | partial unique index + 409 + `DoubleBookingTest` |
| 2 | Idempotency | done | — | `idempotency_key` table + `IdempotencyTest` |
| 3 | Migrations | done | — | Flyway V1–V6, `ddl-auto: validate` (booking needs switch) |
| 4 | Outbox | done | — | `outbox_event`, `processed_event`, `OutboxRetryTest` |
| 5 | Payment | done | — | Stripe test mode, webhook guard, hold, refund, `PaymentWebhookTest`, `CancelFreesSlotTest` |
| 6 | Proof and numbers | partially done | — | README flow picture, 7 booking tests; numbers: duplicate rate 0, bookings/sec and email p95 missing |
| 7 | AI suggestion | done | — | `POST /api/ai/message` tools, golden set 32/36, p95 ~14 s |
| 7b | JWT refresh rotation + reuse detection | done | +? | `/auth/refresh` rotates, replay revokes family, 401 + cookie clear; `resetPassword` revokes all in one transaction; V2 matches entity |
| 8 | Finish auth hardening | **todo (next)** | 57 → ~64 | cleanup job, SecureRandom + hashed codes + max tries, Bucket4j rate limit, remove `System.out.println`, booking `ddl-auto: validate`, cookie clear on expired |
| 9 | Real tests for user-service | todo | ~64 → ~74 | `AbstractIntegrationTest` + Testcontainers; `RefreshFlowTest` + 9 scenarios; 20+ tests total |
| 10 | API quality | todo | ~74 → ~80 | `@Valid` on all DTOs, `ProblemDetail` errors, typed exceptions, Swagger/OpenAPI |
| 11 | CI and observability | todo | ~80 → ~86 | real `ci.yml` with 5 jobs, Actuator, correlation ID, JSON logs, non-root images |
| 12 | Frontend polish | todo | ~86 → ~89 | 401 redirect, loading/empty/error states, error boundary, form validation, a11y, responsive, lint/typecheck |
| 13 | Load and numbers | todo | ~89 → ~91 | bookings/sec, email delay p95, AI numbers, missing indexes, pagination |
| 14 | Docs and demo polish | todo | ~91 → ~93 | README top, test evidence, run book, security notes, known limits, demo script, dead code cleanup |

Learning phases 15–23 (refresh races, 2FA, Redis, CQRS/event sourcing, GraphQL, Kafka, Kubernetes, AI depth, mobile) are in `ROADMAP.md`. They start only after Phase 14 passes. They do not change the 90+ target.

---

## 6. Full feature and skill showcase (currently built)

Everything below is in the repository today. Paths are relative to the service `src/main/java/com/apointy/...` or `frontend/src/`.

### 6.1 Platform, architecture and delivery

| Feature | Where | Notes |
|---|---|---|
| Microservices parent POM | `pom.xml` (`microservices-parent`) | Shared dependency and plugin management |
| Service discovery | `eureka-server` (`8761`) | All services register; gateway routes with `lb://` |
| API gateway (reactive) | `gateway` (`8080`) | Spring Cloud Gateway WebFlux, LoadBalancer, Eureka client |
| Routing rules | `gateway/.../application.yaml` | `/auth/**`, `/api/user/**`, `/api/business/**`, `/api/cloudinary/**` → user-service; `/api/service/**`, `/api/service-category/**`, `/api/appointment/**`, `/api/business-holiday/**`, `/api/ai/**`, `/api/payment/**` → booking-service |
| JWT filter at edge | `gateway/.../JwtAuthenticationFilter.java` | Checks Bearer access token, adds `X-User-Id`; skips `/auth/**` except `/auth/jwt` |
| Google OAuth2 redirect | `gateway/.../OAuth2LoginSuccessHandler.java` + `SecurityConfiguration.java` | OAuth2 client login on gateway, redirects to frontend callback |
| Shared JWT library | `gateway/.../JwtService.java`, `user-service/.../JwtService.java` | JJWT; access 15 min, refresh 60 min; random `jti` so two tokens in the same second differ |
| Service-to-service calls | OpenFeign `UserClient` in booking-service and notification-service; `RestClient` in notification-service and booking-service | User details, batch user lookup |
| Async messaging | RabbitMQ (CloudAMQP over TLS, port 5671) | Exchanges and routing keys for user and appointment events; `JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true` in compose |
| Database | Hosted Postgres, one schema per service | user-service `user_service`; Flyway in user, booking, notification |
| Docker Compose | `docker-compose.yml`, `docker-compose.local.yml` | 5 services, shared `apointy-network`, healthchecks, restart policies |
| Local DB bootstrap script | `scripts/init-local-db.sql` | Helper SQL |
| Config hygiene | `.gitignore`, per-service `.env` | Secrets in env only; all `.env` ignored by git (checked with `git check-ignore`) |
| Docs in repo | `README.md`, `ROADMAP.md`, `STATUS.md`, `PHASE7.md` | Architecture, flow diagram, roadmap, score sheet |

### 6.2 user-service (`8081`, auth and accounts)

| Feature | Endpoint / file | What it does |
|---|---|---|
| Signup with role | `POST /auth/signup` → `AuthenticationController`, `AuthenticationService.signup` | Validates DTO (`@Valid`: name, email, password size 8+, pattern, role); rejects duplicate email; BCrypt hashes password; creates 6-digit code with 5 min expiry; for `BUSINESS_OWNER` also creates a Business row; publishes account-verification event |
| Account verification | `POST /auth/verify` | Checks expiry + code, enables user, clears code |
| Resend verification | `POST /auth/resend` | New code + new expiry, sends email event; used automatically by login when account is disabled |
| Login | `POST /auth/login` | `AuthenticationManager` check, returns user DTO + access token, sets refresh cookie, saves refresh row with new `familyId` |
| Refresh rotation | `POST /auth/refresh` (`@Transactional`) | Finds active row by SHA-256 hash, revokes it, checks expiry, makes new access + refresh token, inserts new row in same family, sets new cookie |
| Refresh reuse detection | `POST /auth/refresh` | If token exists in DB but is revoked → revokes all active rows of that family, clears cookie, returns 401 |
| Logout | `POST /auth/logout` | Revokes matching active row if found, always clears cookie, always 200 |
| Current user | `GET /auth/jwt` | Reads `X-User-Id` header from gateway, returns `UserResponseDto` |
| Google sync | `POST /auth/google-sync` | Calls Google `userinfo` endpoint, creates or loads user (provider check), saves refresh row, sets cookie, returns user + access token |
| Password reset email | `POST /auth/password-email` | Generates 5-min code, saves, publishes password-verification event |
| Check reset code | `PUT /auth/password-code` | Null/expiry guard, compares code, sets `passwordValidation = true`, clears code |
| Resend reset code | `PUT /auth/password-code-resend` | New code + expiry, publishes email event |
| Reset password | `PUT /auth/password-reset` (`@Transactional`) | Checks match + validation flag, BCrypt hashes new password, clears flag/codes, revokes all active refresh tokens of the user, saves |
| Token hashing | `TokenHasher` (`@Component`) | SHA-256 hex; only hashes are stored, never raw refresh tokens |
| Refresh token entity | `RefreshToken` + `RefreshTokenRepository` | `familyId`, `revokedAt`, `expiresAt`, `createdAt` (`@CreationTimestamp`), lazy `User`; queries by hash, active hash, user, family |
| Password change rules | `SecurityConfiguration`, `ApplicationConfiguration` | BCrypt `PasswordEncoder`, `AuthenticationManager`, stateless API config |
| Disabled account handling | `UserDisabledException` + `GlobalExceptionHandler` | Login on unverified account triggers resend and returns a special response with `userId` |
| Response DTO | `UserResponseDto` | Avoids returning the full `User` entity |
| Business profile | `BusinessController` (`/api/business`: list, by user, by user batch, update) + `BusinessService` | Owner business data management; batch lookup for other services |
| User lookups | `UserController` (`/api/users`: list, by id, batch) | Used by booking/notification services via Feign |
| Image upload | `CloudinaryController` + `CloudinaryService` + `CloudinaryConfig` | Upload business images to Cloudinary |
| Rabbit config | `RabbitConfig` | Exchanges/queues for notification flows |
| Migration | `V1__baseline.sql`, `V2__refresh_tokens.sql`; `ddl-auto: validate` | Schema is versioned; V2 matches the `RefreshToken` entity |

### 6.3 booking-service (`8082`, core domain)

| Feature | Endpoint / file | What it does |
|---|---|---|
| Service CRUD | `/api/service` (`GET`, `GET /price`, `GET /user-id`, `POST`, `PUT /{id}`, `DELETE /{id}`) | Owner manages services: name, duration enum, price, category, description, open/close hours, break time, availability |
| Service categories | `GET /api/service-category` | List categories |
| Business holidays | `/api/business-holiday` (create, list, update by id, delete by id) | Single-day and recurring holidays with reasoning and time windows |
| Availability | `GET /api/appointment/available` + `AppointmentService` | Free slots from service hours, holidays, and existing bookings |
| Create appointment | `POST /api/appointment` (`@Transactional`) | Full booking pipeline — see the reliability rows below |
| List appointments | `GET /api/appointment` (filters by user/owner/service via query) | Customer and owner lists, status filters |
| Update appointment status | `PUT /api/appointment/{id}` | Status change; writes outbox update event |
| Queue position | `GET /api/appointment/{id}/queue-position` | Counts earlier CONFIRMED bookings for the same service and date |
| Payment info | `GET /api/appointment/{id}/payment` | Returns payment info for a booking |
| Double-booking guard | `Appointment` entity + `V4__slot_partial_unique.sql` | Partial unique index on `(service_id, date, time)` where status is not CANCELLED/EXPIRED; duplicate key → **409** |
| Idempotency | `IdempotencyKey`, `IdempotencyKeyRepository`, `AppointmentService.requestHash`, `IdempotencyKeyCleanupService` | `Idempotency-Key` header; stores SHA-256 request hash and the saved answer; same key + same body → same answer, no new row; same key + different body → 409; cleanup scheduler hourly |
| Transactional outbox | `OutboxEvent`, `OutboxEventService` (@Scheduled every 1 s), `OutboxEventRepository` | Booking + idempotency key + outbox row in one transaction; sender publishes to RabbitMQ and retries with backoff; never loses an email if broker is down |
| Reminder scheduler | `ReminderService` (@Scheduled every 1 min) | Finds CONFIRMED appointments in the next 60 minutes without reminder, writes reminder outbox event, marks `reminderSent` |
| Auto-expire scheduler | `AppointmentService.processPastAppointments` (@Scheduled hourly) | Marks old non-completed appointments EXPIRED |
| Status model | `AppointmentStatus`, `PaymentStatus`, `OutboxEventStatus`, `BusinessHolidayType`, `ServiceDuration` enums | Explicit state names |
| Stripe payments | `PaymentController` (`POST /api/payment/webhook`), `PaymentService`, `StripeConfig`, `StripeEvent` | PaymentIntent create; appointment starts `PENDING_PAYMENT`; webhook verifies signature; duplicate `StripeEvent` id ignored; success → payment SUCCEEDED + appointment CONFIRMED + email; 15-min hold scheduler cancels stale pending payments and checks Stripe state; if payment succeeds after cancel/expire → automatic refund and payment REFUNDED |
| Payment webhook guard | `StripeEvent` + `V5__stripe_event.sql` | Stores handled webhook event ids |
| Schema checks | `V6__apointment_status_check.sql` + Flyway V1–V6 | Status check constraint |
| AI suggestions | `POST /api/ai/message` (and legacy `/api/ai/suggest` docs) → `AiController`, `GeminiService`, `ToolDispatcher`, `AiConfig` | Gemini API via `RestClient`; loads real services and free slots from DB; tool calling: `searchServices`, `findSlots`, `findFreeServices`; DB guardrail verifies chosen slot; logs input, output, tokens, latency; fixed answer shape |
| AI quality proof | `booking-service/src/test/resources/golden-set.jsonl` + `seed-golden-set.sql` | 36 golden requests, score 32/36, p95 ~14 s (README) |
| User service integration | `clients/UserClient` (Feign) | Fetch user details for emails/responses |
| Rabbit config | `configs/RabbitConfig` | Exchanges, queues, routing keys, outbox-id header |
| Booking tests | `DoubleBookingTest`, `IdempotencyTest`, `OutboxRetryTest`, `PaymentWebhookTest`, `CancelFreesSlotTest`, `BookingServiceApplicationTests` | Testcontainers Postgres + RabbitMQ; real migrations; concurrency test with latches for double booking |

### 6.4 notification-service (`8083`, messaging)

| Feature | Where | What it does |
|---|---|---|
| Brevo email client | `BrevoEmailService` (RestClient) | Sends verification, password reset, booking created/update, and appointment reminder emails |
| Rabbit listeners | `NotificationService` | `appointmentQueue`, `userQueue`, `reminderQueue`; routes by routing key header |
| Duplicate protection | `ProcessedEvent`, `ProcessedEventRepository`, `V1__processed_event.sql` | Stores handled outbox event id; repeated message is skipped |
| Model user fetch | `clients/UserClient` (Feign) | Gets user email/name for emails |
| Schema validation | `ddl-auto: validate` + Flyway | Schema is versioned |
| Twilio dependency | `notification-service/pom.xml` | Library present for SMS learning; no SMS sender code yet (reminders go by email) |

### 6.5 gateway (`8080`, edge)

| Feature | Where | What it does |
|---|---|---|
| JWT verification | `JwtAuthenticationFilter`, `JwtService` | Validates access tokens on protected routes, rejects expired/invalid, injects `X-User-Id` header for downstream services |
| Auth route exception | `JwtAuthenticationFilter` | `/auth/**` public except `/auth/jwt` (which verifies bearer token) |
| OAuth2 login | `OAuth2LoginSuccessHandler`, `SecurityConfiguration` | Redirects Google callback to frontend with a short-lived code/token handoff |
| Reactive gateway security | `SecurityConfiguration` + Spring WebFlux Gateway | CORS/security rules, stateless |
| Service routing | `application.yaml` | Load-balanced routing via Eureka (`lb://`) |

### 6.6 frontend (`5173`, React 19 + TypeScript + Vite)

| Feature | Where | What it does |
|---|---|---|
| State and data layer | `lib/AppProvider.tsx`, `@tanstack/react-query`, `lib/client.ts` | Auth context bootstraps from `/auth/jwt`; React Query for server state; axios with Bearer interceptor |
| Token storage and refresh | `lib/authToken.ts`, `lib/client.ts` | Access token in memory only (not localStorage); on 401 one shared `refreshPromise` retries the request; skips `/auth/` URLs; clears token when refresh fails |
| Typed API modules | `api/user.ts`, `api/appointment.ts`, `api/service.ts`, `api/serviceCategory.ts`, `api/holiday.ts`, `api/business.ts`, `api/cloudinary.ts`, `api/ai.ts` | One module per domain |
| Route guards | `components/middleware/AuthRequiredRoute.tsx`, `CustomerRoute.tsx`, `OwnerRoute.tsx`, `NonAuthRequiredRoute.tsx` | Role-based routing and redirects |
| Auth pages | `Login.tsx`, `Signup.tsx`, `Verify.tsx` (OTP), `PasswordReset.tsx` + `PasswordResetEmail/Code/Form`, `SocialCallback.tsx` | Full auth flows including Google callback and 3-step reset |
| Landing page | `Home.tsx` + `components/elements/home/Hero.tsx`, `SectionNeed.tsx`, `SectionBuilt.tsx` | Marketing sections |
| Customer dashboard | `CustomerDashboard.tsx` + `DashboardAppointmentCard.tsx` | Upcoming count, pending count, total bookings, next appointments |
| Booking wizard | `CustomerBookNow.tsx`, `AppointmentServices.tsx`, `TimeAndDatePicker.tsx`, `TimeSlotSelector.tsx`, `DateSelector.tsx`, `ConfirmBooking.tsx` | 3 steps: pick service with filters (name, category, duration, price range via rc-slider), pick free date/time, confirm |
| Stripe payment UI | `PaymentModal.tsx`, `lib/stripe.ts`, `@stripe/react-stripe-js` | Stripe Elements card form, confirm payment, error handling |
| Customer appointments | `CustomerAppointments.tsx`, shared `AppointmentCard.tsx` | Upcoming vs past/canceled tabs |
| Owner dashboard | `OwnerDashboard.tsx` | Today, pending, active services metrics and schedule |
| Owner services | `OwnerServices.tsx`, `BusinessDataForm.tsx`, `CreateNewServiceForm.tsx`, `UpdateServiceForm.tsx`, `BusinessHolidayModal.tsx`, `CreateBusinessHolidayForm.tsx`, `UpdateBusinessHolidayForm.tsx`, `HolidayCard.tsx` | Business profile + image, service create/update/delete (SweetAlert2 confirm), holidays CRUD |
| Owner appointments | `OwnerAppointments.tsx` | Status filters using `getAppointmentByOwnerId` |
| Today's queue | `TodaysQueue.tsx`, `QueueAppointmentCard.tsx` | Today's appointments in order, current position, advance status (completed, no-show) |
| AI assistant | `AiChatWidget.tsx`, `AiAnswer.tsx`, `api/ai.ts` | Chat widget that calls `/api/ai/message` and shows the suggested service/slot |
| Shared UI kit | `components/common/*`, `components/ui/*` (Radix select/popover/button/input/calendar/input-otp), Tailwind CSS 4, lucide icons | Header/footer, loader, modal, pagination, badge, toasts (`react-toastify`) |
| Build and lint | `package.json` | `npm run dev`, `build` = `tsc -b && vite build`, `lint` = `eslint .` (no test runner yet) |

### 6.7 Skills demonstrated by the current code

| Skill / practice | Evidence in repo |
|---|---|
| Microservices architecture | 5 Spring services + Eureka + gateway + Feign + RabbitMQ + independent DB schemas |
| Spring Boot backend (REST, JPA, Security, Validation) | Controllers, DTO layers, repositories, `@Transactional` services, BCrypt, `@Valid` on signup, security configs |
| Database design and migrations | Flyway V1–V6 booking, V1 notification, V1–V2 user; partial unique index; status check constraint; `ddl-auto: validate` (user, notification) |
| Concurrency correctness | DB unique index + 409, `@Transactional` booking, latch-based parallel test, reusable transaction boundary reasoning |
| Distributed reliability patterns | Idempotency keys + request hash + stored response; transactional outbox + 1 s poller + retry backoff; consumer dedupe table; cleanup schedulers |
| Payments integration | Stripe PaymentIntent, signed webhook, event dedupe, hold timeout scheduler, cancel/confirm/refund compensation |
| Auth and token security | JWT access + rotating refresh, SHA-256 token hashes, family-id reuse detection, `httpOnly`/`Secure`/`SameSite=None` cookie, password reset revokes sessions, access token in memory on client, single-flight refresh |
| OAuth2 | Google OAuth2 at gateway + `/auth/google-sync` + frontend callback |
| Async messaging | RabbitMQ exchanges/queues/routing keys, AMQP headers for outbox id, CloudAMQP TLS, JSON payload serialization |
| Third-party integrations | Gemini API tool calling (RestClient), Brevo email, Cloudinary uploads, Stripe, Google userinfo |
| AI engineering | DB-grounded prompt facts, tool calling, guardrail check, golden set benchmark (32/36), token/latency logging |
| Frontend engineering | React 19 + TypeScript, React Router 7, React Query, axios interceptors, role-based guards, Tailwind 4 + Radix, OTP input, day-picker, rc-slider, Stripe Elements, toast UX |
| Testing | JUnit 5 + Testcontainers (Postgres, RabbitMQ), concurrency test, integration tests for idempotency/outbox/payment/cancel |
| DevOps basics | Docker Compose with healthchecks/restarts, Eureka discovery, env-based config, `.env` ignored, production-style architecture |
| Scheduled jobs | Outbox sender (1 s), payment hold cancel (60 s), reminders (60 s), past appointment expiry (1 h), idempotency cleanup (1 h) |
| Documentation | README with mermaid flow, architecture sections, roadmap, status/rubric sheet |

---

## 7. Known gaps and risks (current)

1. `user-service` has no auth tests. Bugs were found by reading only.
2. No rate limit on `/login`, `/refresh`, password endpoints.
3. Codes use `Random`, stored plain, no max tries. Unlimited guesses in 5 minutes.
4. Expired refresh rows stay in the table forever. No cleanup job.
5. `System.out.println(user)` in `processOAuthPostLogin` prints password hash and codes.
6. `/refresh` expired branch returns 401 without clearing the cookie.
7. Two tabs refresh at the same time can revoke the family (false reuse). Deferred to Phase 15.
8. `booking-service` still has `ddl-auto: update` although Flyway exists.
9. Errors are plain strings; `GlobalExceptionHandler` returns 400 for most exceptions.
10. `LoginUserDto` and password DTOs have no validation annotations.
11. No Actuator, no correlation ID. CI workflow is a stub.
12. README missing numbers for bookings/sec and email delay p95.
13. `Untitled` file at repo root is junk (delete in Phase 14).
14. No frontend tests.
15. `User.toString()` includes password and codes (do not log it).

---

## 8. How the next AI should update this file

After each phase, edit only these parts:
1. **Snapshot right now** table: update next phase, current score, last verified facts.
2. **Current score** table: change the area scores and total. Put the new evidence in the "Why" column.
3. **Phase status** table: change status and proof for the finished phase.
4. **Known gaps**: remove fixed gaps, add new ones.

Rules for the ranking AI:
- Verify a phase from code, tests and commands, not from the roadmap text.
- Score an area at half weight if the claim has no test, command or measured number.
- Do not raise the score for dead code, comments or new documentation without a matching test or command.
- Keep the weights fixed: Core 25, Reliability 15, Tests/CI 20, Security 15, API 10, Observability 5, Frontend 5, Docs 5.
- Total = sum of `weight * score/10`. One decimal is enough.
- If a phase is marked done but its check fails, keep its score and state the failure.
- The target is 90+ only after Phase 14. Learning phases 15–23 do not count toward the 90+ target.

### Score log

| Date | Phase finished | Total /100 | Evidence / note |
|---|---|---:|---|
| 2027-01-02 | Snapshot before Phase 8 | 57 | 6 booking integration tests; auth rotation + reuse detection; no user auth tests; CI stub |
