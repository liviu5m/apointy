# Apointy Roadmap

What to build, in order, and how to prove each step is done.
One phase at a time. Do not start a phase before the check of the last one passes.

## Current state (start point)

The stack runs locally today:

| What | Command | URL |
|---|---|---|
| 5 services | `docker compose up -d` | gateway `8080`, eureka `8761`, user `8081`, booking `8082`, notification `8083` |
| frontend | `cd frontend && npm run dev` | `http://localhost:5173` |
| database and broker | hosted Postgres and CloudAMQP | values in each `*/.env` |

Two local-only settings are already in place and must stay:

- `JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true` in `docker-compose.yml`. Docker has no IPv6 route, so Java must pick the IPv4 address of the broker.
- `RABBIT_MQ_PORT=5671` in the three `.env` files. CloudAMQP uses 5671 for TLS. The yaml sets `ssl.enabled: true`.

Known gaps, all real:

1. No double-booking protection. `AppointmentService.createAppointment` saves without a slot check.
2. No idempotency. A repeated request makes a second row.
3. No payment code. `Service.price` is not used as money.
4. No migrations. `ddl-auto: update` builds the schema.
5. No outbox. If the broker is down, the email is lost.
6. Almost no tests. Five context tests only.

### Progress

| Phase | Status | Proof |
|---|---|---|
| 1 — Stop double booking | done | partial unique index + `409` handler + `DoubleBookingTest` |
| 2 — Idempotency | done | `idempotency_key` table + `IdempotencyTest` |
| 3 — Migrations | done | Flyway `V1`–`V6`, `ddl-auto: validate` |
| 4 — Never lose an email | done | `outbox_event` + 1 s sender + `processed_event` + `OutboxRetryTest` |
| 5 — Payment | done | Stripe test mode, webhook guard, hold + cancel, refund + `PaymentWebhookTest`, `CancelFreesSlotTest` |
| 6 — Proof and numbers | done (1 of 3 numbers measured, see Phase 6) | README flow picture + 7 passing tests |
| 7 — AI feature | next | not started |

---

## Phase 1 — Stop double booking

Goal: two users cannot book the same slot. The second one gets a clear error.

1. **Database rule.** Add a unique rule on (`service_id`, `date`, `time`) to the appointment table.
   - File: `booking-service/src/main/java/com/apointy/booking_service/models/Appointment.java`
   - Use `@Table(uniqueConstraints = @UniqueConstraint(columnNames = {...}))`.
   - The database is the last guard. It holds even if two servers run at once.
2. **One transaction.** Put `@Transactional` on `createAppointment`.
   - File: `booking-service/.../service/AppointmentService.java`
3. **Clear error.** Catch the duplicate key error and return HTTP 409 with a short message.
   - File: `booking-service/.../handlers/GlobalExceptionHandler.java`
4. **Check that it works.**
   - Run two `POST /appointments` for the same slot at the same time, for example with `curl ... & curl ... &`.
   - Expect one `201` and one `409`.
   - Query the table: exactly one row.

Concept to learn: why an application-level check alone is not enough, and what a race condition is.

## Phase 2 — Idempotency

Goal: the same request sent twice makes one booking.

1. The client sends a header `Idempotency-Key` on `POST /appointments`.
2. New table `idempotency_key`: the key (unique), the user, the request hash, the stored answer, the time.
3. On each request: look up the key first.
   - Key not found: do the work, save the key and the answer in the same transaction.
   - Key found and the request hash matches: return the stored answer, do no work.
   - Key found and the hash differs: return `409`.
4. Delete old keys after 24 hours (one scheduler method).
5. **Check that it works.** Send the same body with the same key twice. Expect two responses with the same body and one row in the database.

Concept to learn: at-least-once delivery, why a retry without a key is a duplicate, and what "exactly once" really means.

## Phase 3 — Database migrations

Goal: the schema is versioned, and no one changes it by accident.

1. Add the Flyway dependency to `user-service` and `booking-service`.
2. Generate the first migration from the current schema (`V1__baseline.sql`). Take it from the live database, not from your memory.
3. Add `V2__unique_slot.sql` for the rule from Phase 1.
4. Set `ddl-auto: validate` in both `application.yaml` files. Leave Flyway to create tables.
5. **Check that it works.** Delete a column by hand, start the service, and watch `validate` fail. Then restart with the column back and see it pass.

Concept to learn: why schema changes must be files in git, and how to run a change on a database that already has data.

## Phase 4 — Never lose an email

Goal: a booking always sends its email, even if RabbitMQ is down for an hour.

1. New table `outbox_event`: id, type, payload, status, tries, created_at.
2. `createAppointment` writes the booking and the outbox row in the **same** transaction. Delete the current direct `rabbitTemplate.convertAndSend`.
3. A sender runs every second: read new rows, publish to RabbitMQ, mark them sent. On failure, keep them and retry with a growing delay.
4. Consumer side in `notification-service`: keep a table of handled event ids and skip an id you already handled.
5. Add a dead-letter queue for messages that fail many times.
6. **Check that it works.** Stop the broker, book a slot, see the row stay `PENDING`. Start the broker, see it become `SENT` and the email arrive.

Concept to learn: the outbox pattern, why "save then publish" loses data, and what a dead-letter queue is for.

## Phase 5 — Payment

Goal: a booking is paid, and money never moves without a booking.

1. Use Stripe **test mode** first. Keys go in `.env`, never in git.
2. Amount comes from `Service.price`. Store money in the smallest unit (bani, cents) as a whole number, never as a decimal.
3. New table `payment`: booking id, provider id, amount, status.
4. Flow: create booking as `PENDING_PAYMENT` → create payment → wait for the webhook → set `CONFIRMED`.
5. Compensation: if payment fails or a timeout passes, cancel the booking and free the slot.
6. Handle the Stripe webhook and ignore a repeated event id.
7. **Check that it works.** Pay with the test card `4242 4242 4242 4242` and see the booking confirmed. Pay with a card that fails and see the slot free again.

Concept to learn: the saga pattern, compensation, and why a payment must be idempotent.

## Phase 6 — Proof and numbers

Goal: you can show the work, not just describe it.

**Status: done.**

1. Five integration tests with Testcontainers — **done**, all pass with `cd booking-service && sh mvnw clean test`:
   - `DoubleBookingTest` — same slot twice → one booking
   - `IdempotencyTest` — same key twice → one row; different body → conflict
   - `OutboxRetryTest` — broker failure keeps the row `PENDING`, retry sends it when the broker works
   - `PaymentWebhookTest` — payment webhook twice → one payment, one email event
   - `CancelFreesSlotTest` — cancel frees the slot
2. README section with one request-flow picture — **done** (`Booking and payment request flow` in README).
3. Three measured numbers:
   - duplicate rate (must be 0) — **measured: 0** (parallel same-slot bookings in `DoubleBookingTest` create one row)
   - bookings per second — **not measured** (depends on host and DB location; optional, measure with a load script and state the conditions)
   - email delay p95 — **not measured** (compare `outbox_event.created_at` with `processed_event.processed_at` on ~100 bookings; optional)

Concept to learn: a test that runs the real database and the real broker catches what a mock hides.

## Phase 7 — AI feature

Goal: a user writes what they want in normal words and gets real free slots. Then you measure how good it is.

Do not build a chat bot. Build one narrow job with a clear answer.

1. **Fix the job and the output.** Endpoint `POST /ai/suggest` in `booking-service`. Input: text such as "haircut Saturday morning, under 200 lei". Output: a fixed JSON shape — `serviceId`, `date`, `time`, `note`. No free text answer.
2. **Give the model facts, not memory.** Before the call, load from your database: services, duration, price, and the free slots for the next 14 days. Put that in the prompt. The model may only choose from this list.
3. **Build a golden set.** Write 30 real requests by hand with the answer you expect. Keep it in `booking-service/src/test/resources/golden-set.jsonl`. This file is the yardstick for every later change.
4. **First version: one prompt, no tools.** Run it on all 30. Score = correct answers / 30. Write the number down. Expect a weak score.
5. **Second version: tool calling.** Give the model one function, `findSlots(serviceId, date)`, and let it call your API instead of guessing slots. Score again. Keep the change only if the score goes up.
6. **Guardrails.**
   - Check the chosen slot in the database before you show it. If it is not free, return the normal booking form.
   - Cap the output to one suggestion.
   - Log the input, the output, the tokens and the latency of every call.
7. **Measure cost and speed.** Price per 1,000 requests. p95 latency. Set a budget line in the README.
8. **Write down the result.** Score before and after, cost, latency. This table is the story you tell in an interview.

Rules:

- No fine-tuning. The golden set is the real work, not the model.
- No AI in the booking path itself. The model suggests. Your code decides and writes.
- Store no user secrets in the prompt. Send only what the task needs.

Concept to learn: evaluation before cleverness, grounding the model in your own data, and the cost of one call.

---

## Not in this roadmap

- Live analytics dashboard.
- Deploy to a public server.
- Mobile app.

Add them after Phase 7 passes.

## Weekly rhythm

- 7 hours a week. One phase takes about two weeks.
- Every week: one commit that passes its own check, and 3 lines in a log file saying what broke and what you learned.
