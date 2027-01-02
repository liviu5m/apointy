# Apointy

Apointy is a microservice-based appointment scheduling platform for customers and business owners.

It provides:
- A customer-facing booking experience.
- A business owner dashboard for managing services, availability, and queues.
- A notification pipeline for emails and reminders.
- A production-ready microservice infrastructure (Eureka, API Gateway, RabbitMQ, PostgreSQL, Docker Compose).

This README focuses on showcasing the features you built and documenting the infrastructure and environment configuration.

---

## Architecture Overview

Apointy is organized as a set of Spring Boot microservices plus a React SPA frontend:

- **frontend** (React + TypeScript + Vite)
  - Customer and owner web app.
  - Talks only to the **gateway** via `VITE_API_URL`.

- **gateway**
  - Entry point for all HTTP traffic.
  - Performs JWT verification and secures routes.
  - Handles Google OAuth2 login redirects.
  - Proxies requests to downstream services via Eureka service discovery.

- **eureka-server**
  - Service registry for all backend services.
  - All Spring services (user, booking, notification, gateway) register here.

- **user-service**
  - Authentication and authorization.
  - User registration, login, Google account sync.
  - Email verification and password reset flows.
  - Business profile management.
  - Cloudinary integration for media uploads.
  - Publishes verification events to RabbitMQ.

- **booking-service**
  - Manages services, service categories and business holidays.
  - Appointment creation, availability checks and status updates.
  - Double-booking guard: a partial unique index on (`service_id`, `date`, `time`) for active appointments returns `409` on the second request.
  - Idempotency: `Idempotency-Key` header, stored request hash and stored answer, `409` on a key reuse with a different body.
  - Transactional outbox: appointment + idempotency key + outbox event in one transaction; a sender runs every second and retries with backoff.
  - Stripe payments: `PENDING_PAYMENT` booking, payment intent, webhook with duplicate event guard, 15-minute hold, refund if payment succeeds after cancel/expire.
  - Talks to user-service via REST client for user/business information.

- **notification-service**
  - Consumes RabbitMQ messages from user-service and booking-service.
  - Sends email notifications (verification, appointment updates, reminders) via Brevo.
  - Keeps a `processed_event` table keyed by the outbox event id, so a repeated message is skipped.

All services are wired together via **docker-compose** on a shared network (`apointy-network`).

### Booking and payment request flow

```mermaid
flowchart TD
    A[Browser] --> B[Gateway: JWT check]
    B --> C[booking-service: POST /api/appointment]
    C --> D{Idempotency-Key seen?}
    D -- same key, same body --> R[Return stored booking answer]
    D -- same key, different body --> X[409 Conflict]
    D -- new or no key --> T[One database transaction]
    T --> T1[Insert appointment PENDING_PAYMENT<br/>unique active slot index]
    T --> T2[Insert idempotency_key]
    T --> T3[Insert outbox_event PENDING]
    T1 --> P[Stripe PaymentIntent.create<br/>insert payment PENDING]
    T3 --> O[Outbox sender: every 1 second]
    O --> MQ[(RabbitMQ)]
    MQ --> N[notification-service<br/>skip if processed_event has id<br/>else send email + save processed_event]
    S[Stripe webhook] --> W[booking-service: handleEvent]
    W --> E{stripe_event id seen?}
    E -- yes --> I[Ignore duplicate]
    E -- no --> F{payment already SUCCEEDED or REFUNDED?}
    F -- yes --> I2[Do nothing]
    F -- no --> G{appointment CANCELLED or EXPIRED?}
    G -- yes --> RF[Refund via Stripe, payment REFUNDED]
    G -- no --> CF[payment SUCCEEDED, appointment CONFIRMED, outbox email]
```

The unique slot index covers only active statuses (`status NOT IN ('CANCELLED', 'EXPIRED')`), so cancelling a booking frees the slot while keeping the row for history.

---

## Frontend Features

### Authentication & Onboarding
- Email/password signup with:
  - Role selection: **customer** or **business_owner**.
  - Validation and detailed error feedback using React Toastify.
- Email verification flow:
  - After signup, user is redirected to `/auth/verify`.
  - 6-digit code input using `InputOTP`.
  - Support for resending verification codes.
- Login flow:
  - Email/password login at `/auth/login`.
  - Handles backend errors (including "account not verified" ? redirect to verify page).
  - "Forgot password" link that starts a multi-step reset flow.
- Password reset:
  - `/auth/password-reset` orchestrates three screens:
    - Enter email (PasswordResetEmail).
    - Enter verification code (PasswordResetCode).
    - Enter new password (PasswordResetForm).
- Google OAuth login:
  - `Login` page triggers redirect to `VITE_API_URL + "/oauth2/authorization/google"`.
  - `SocialCallback` page handles `/auth/social-callback` after Google login.
  - User chooses a role (customer or business owner) for the synced account.
  - Frontend calls `googleSyncAccount` to finish the OAuth login and store the user.

### Global State & Layout
- Central `AppProvider`:
  - Fetches the currently authenticated user via `/auth/jwt`.
  - Stores the user in React context and exposes `setUser`.
  - Shows a full-screen loader until user state is resolved.
- Layout components:
  - `BodyLayout` wraps all dashboard and app pages with shared header/footer and navigation.
- Toast notifications:
  - Shared `ToastContainer` and consistent use of `toast` for success and errors.

### Customer Experience

Routes under `/customer/*` are protected by **CustomerRoute**.

- **Customer Dashboard** (`/customer/dashboard`)
  - Fetches the customer�s appointments with `getAppointmentByUserId`.
  - Key metrics:
    - Upcoming appointments (PENDING/CONFIRMED and today or future).
    - Pending requests count.
    - Total bookings.
  - "Upcoming Schedule" list of the next few appointments with quick access to book new ones.

- **Book Appointment** (`/customer/book-now`)
  - 3-step booking wizard:
    1. **Service selection** (`AppointmentServices` component)
       - Lists available business services with category, price, and duration.
       - Uses filters (name, category, duration, price range) powered by `getAllServices`.
    2. **Date & time selection** (`TimeAndDatePicker` & `TimeSlotSelector`)
       - Uses `checkAvailabilityAppointment` to display only free time slots.
       - Respects business holidays and existing bookings.
    3. **Confirmation** (`ConfirmBooking`)
       - Final summary plus confirmation call to `createAppointmentFunc`.

- **Customer Appointments** (`/customer/appointments`)
  - Splits appointments into:
    - Upcoming (PENDING/CONFIRMED).
    - Past & canceled (CANCELLED/COMPLETED/NO_SHOW/EXPIRED).
  - Reuses a shared `AppointmentCard` component for consistent display.

### Business Owner Experience

Routes under `/owner/*` are protected by **OwnerRoute**.

- **Owner Dashboard** (`/owner/dashboard`)
  - Metrics for the logged-in business owner:
    - Today�s appointments.
    - Pending requests.
    - Active services.
  - "Upcoming Schedule" section:
    - Computed start/end times using service duration.
    - Status badges (PENDING, CONFIRMED, etc.).

- **Service Management** (`/owner/services`)
  - Business data:
    - Load and edit business profile (name, address, city, description, image) using `BusinessDataForm`.
  - Service CRUD:
    - Create new services (name, duration, price, category, description, hours, availability).
    - Update existing services (`UpdateServiceForm`).
    - Delete services with confirmation dialog using SweetAlert2.
  - Service list card features:
    - Shows business logo or a fallback icon.
    - Displays category, time range, price, duration.
    - Badge for availability.
  - Business holidays:
    - Manage service-specific business holidays using `BusinessHolidayModal`.
    - Create/update holidays with types (single day, recurring), reasoning, and time windows.

- **Owner Appointments** (`/owner/appointments`)
  - Filters appointments by status (`all`, `pending`, `confirmed`, `completed`, `canceled`).
  - Uses `getAppointmentByOwnerId(status)` and `AppointmentCard`.

- **Today�s Queue** (`/owner/queue`)
  - Queue view just for today�s appointments.
  - Determines the "current" appointment index automatically.
  - `QueueAppointmentCard` lets you progress through the queue and update statuses (e.g., COMPLETED, NO_SHOW, etc.).
  - Shows message when all of today�s appointments are processed.

### Shared UI Components & UX
- Reusable components like `Header`, `Footer`, `Loader`, `Modal`, `Pagination`.
- Rich icons via `lucide-react`.
- Advanced inputs:
  - OTP inputs (`input-otp`).
  - Calendar and date pickers (`react-day-picker`, custom `calendar` component).
  - Range slider for price filtering (`rc-slider`).
- Modals used extensively for business data, holiday management, and service create/update.

---

## Backend Service Features

### 1. user-service (Authentication & User Management)

Main responsibilities:
- User registration, login and role management.
- Email verification and password reset.
- Google OAuth2 account sync.
- Business profile support.
- Cloudinary media uploads.
- Publishing verification notifications to the notification service.

Key components:
- `AuthenticationController` & `AuthenticationService`:
  - `/auth/signup` � register user with role and credentials.
  - `/auth/login` � email/password login, sets secure cookies for the frontend.
  - `/auth/verify` � verify account by code.
  - `/auth/resend` � resend verification code.
  - `/auth/password-email`, `/auth/password-code`, `/auth/password-code-resend`, `/auth/password-reset` � full password reset pipeline.
  - `/auth/google-sync` � transforms a Google access token and chosen role into an application user.
- `UserController` & `UserService`:
  - Fetch currently authenticated user (used by frontend `getUser`).
  - Manage core user data.
- `BusinessController` & `BusinessService`:
  - CRUD endpoints for business details (name, address, city, description, image URL).
  - Used by the owner-facing business data forms.
- `CloudinaryController` & `CloudinaryService`:
  - Uploads images to Cloudinary using credentials from `.env`.
- `JwtService` & `SecurityConfiguration`:
  - JWT generation and validation.
  - Role-based access control on API endpoints.
- `RabbitConfig` and `VerificationNotificationRequest`:
  - Publishes email verification events to RabbitMQ for notification-service to consume.

### 2. booking-service (Services, Availability & Appointments)

Main responsibilities:
- Define services and categories for businesses.
- Manage business holidays and working hours.
- Handle appointment lifecycle: creation, querying, status updates and availability.
- Emit appointment-related notifications and reminders.

Key components:
- `ServiceController`, `ServiceService` & `ServiceCategoryController`:
  - Manage service entities and categories.
  - Support filtering by category, duration and price range.
- `BusinessHolidayController` & `BusinessHolidayService`:
  - Configure holidays by type (one-off, recurring) and time window.
  - Convert UI boolean arrays into `daysRecurring` strings (e.g. "1010100").
- `AppointmentController` & `AppointmentService`:
  - Create appointments from the customer booking flow.
  - Fetch appointments by user and by owner (with filtering by status).
  - Update appointment status (PENDING, CONFIRMED, COMPLETED, CANCELLED, NO_SHOW, EXPIRED).
  - `checkAvailabilityAppointment` endpoint to calculate free time slots per service/date.
  - `/{id}/queue-position` endpoint used by the owner queue UI.
- `ReminderService` & RabbitMQ integration:
  - Sends `AppointmentReminderRequest` messages for upcoming appointments.
  - Sends `AppointmentNotificationUpdate` for status changes.
- `UserClient`:
  - Calls user-service to fetch user/business details when needed.

### AI booking helper (Phase 7)

- `POST /api/ai/message` with body `{"message": "haircut Saturday morning, under 200 lei"}`.
- Returns one fixed JSON shape: `{"serviceId": 11, "date": "2026-12-30", "time": "14:00", "note": "..."}`. When nothing fits, all four keys are still sent, with `null` values and a short `note`.
- Flow: `AiController` → `GeminiService` (model `gemini-3.5-flash-lite`) → `ToolDispatcher` → repositories.
- Tools (`booking-service/src/main/resources/ai/tools.json`): `searchServices`, `findSlots`, `findFreeServices`.
- Guardrail: before returning, the service checks the database that the service is available, the date is within the next 14 days, and the slot is still free. If not, it returns "No suggestion."
- Log line per call (input, output, tokens, latency): `docker compose logs booking-service | grep "ai message"`.

Golden set: `booking-service/src/test/resources/golden-set.jsonl` (36 inputs; services seeded by `seed-golden-set.sql`).

| Metric | Value | How it is measured |
|---|---|---|
| Golden-set score | **32 / 36** | 36 inputs sent to `/api/ai/message`, answers checked against expected service, date and time |
| Failed cases | D2, G2, G3, H6 | D2: model sent a non-JSON note; G2/G3: model ignored the requested time or out-of-range date; H6: model asked for a service instead of suggesting |
| p95 latency | **~14 s** | per request, over the 36 calls (includes tool loop) |
| Average tokens | **2,680 per request** | `usageMetadata.totalTokenCount` summed over the tool loop |
| Cost per 1,000 requests | 2.68M tokens × model price | tokens × price from https://ai.google.dev/gemini-api/docs/pricing |

Budget line: keep AI suggestion under **$1 per 1,000 requests**. Current usage is about 2.68M tokens per 1,000 requests; fill in the model's token price on Google's pricing page and multiply. Note: the free-tier key is limited to 15 requests per minute, so the golden set must be paced.

### 3. notification-service (Email & Notifications)

Main responsibilities:
- Listen for RabbitMQ events from user-service and booking-service.
- Dispatch emails through Brevo.

Key components:
- `RabbitMQConfig` and queues/bindings for:
  - Verification emails.
  - Appointment updates.
  - Appointment reminders.
- `NotificationService` & `BrevoEmailService`:
  - Compose and send various email types with templates.
- `UserClient`:
  - Fetches user data from user-service to know whom to notify.

### 4. gateway (API Gateway & Security)

Main responsibilities:
- Central HTTP entry point at port 8080.
- JWT validation and role-aware routing.
- Handling OAuth2 login success and redirect to frontend.

Key components:
- `JwtAuthenticationFilter` & `SecurityConfiguration`:
  - Inspect JWT from cookies/headers.
  - Protects routes and attaches authentication to downstream requests.
- `OAuth2LoginSuccessHandler`:
  - Handles Google OAuth2 login success.
  - Issues access tokens and redirects to the frontend `/auth/social-callback` with the access token in the URL.
- `JwtService`:
  - Shared JWT utilities for the gateway.

### 5. eureka-server (Service Discovery)

- Standard Spring Cloud Netflix Eureka server.
- All other Spring Boot services register with it and use it for service-to-service communication and gateway routing.

---

## Microservice Infrastructure & docker-compose

`docker-compose.yml` orchestrates the environment:

- Services:
  - `eureka-server` on port `8761`.
  - `user-service` on port `8081`.
  - `booking-service` on port `8082`.
  - `notification-service` on port `8083`.
  - `gateway` on port `8080` (used by the frontend via `VITE_API_URL`).
- Shared network: `apointy-network` to allow services to talk by name.
- Each service uses an `env_file` pointing to its own `.env`.
- Databases (PostgreSQL) and RabbitMQ are expected to be available via the connection strings in `.env`.

---

## Environment Configuration (.env files)

> **Important:** Do not commit real secrets to version control. The variables below describe what each service expects; use your own secure values in local or deployment environments.

### Root-level
There is no root `.env`, but each microservice has its own.

### frontend/.env

- `VITE_API_URL` � Base URL of the gateway (e.g. `http://localhost:8080`).

### gateway/.env

Used by the API gateway for JWT and OAuth2.

- `JWT_SECRET` � Secret key used to sign and verify JWTs.
- `EUREKA_URI` (or equivalent) � URL of the Eureka server (e.g. `http://eureka-server:8761/eureka`).
- `GOOGLE_CLIENT_ID` � OAuth2 client ID for Google.
- `GOOGLE_CLIENT_SECRET` � OAuth2 client secret for Google.

### user-service/.env

Authentication, users and business profiles.

- **Database**
  - `DATABASE_URL` � JDBC url for the PostgreSQL instance used by user-service.
  - `DATABASE_USER` � Database username.
  - `DATABASE_PASSWORD` � Database password.
- **JWT & Security**
  - `JWT_SECRET` � Secret used by user-service when issuing tokens.
- **Email / Brevo**
  - `BREVO_API_KEY` � API key used for transactional emails.
- **Cloudinary** (media uploads)
  - `CLOUDINARY_CLOUD_NAME` � Cloudinary cloud name.
  - `CLOUDINARY_API_KEY` � Cloudinary API key.
  - `CLOUDINARY_API_SECRET` � Cloudinary API secret.
- **RabbitMQ** (messaging to notification-service)
  - `RABBIT_MQ_HOST` � RabbitMQ host.
  - `RABBIT_MQ_PORT` � RabbitMQ port.
  - `RABBIT_MQ_USERNAME` � RabbitMQ username.
  - `RABBIT_MQ_PASSWORD` � RabbitMQ password.
- **Service discovery**
  - `EUREKA_URI` � URL of the Eureka registry.

### booking-service/.env

Manages services, appointments and holidays.

- **Database**
  - `DATABASE_URL` � JDBC url for the booking-service PostgreSQL database.
  - `DATABASE_USER` � Database username.
  - `DATABASE_PASSWORD` � Database password.
- **RabbitMQ**
  - `RABBIT_MQ_HOST` � RabbitMQ host.
  - `RABBIT_MQ_PORT` � RabbitMQ port.
  - `RABBIT_MQ_USERNAME` � RabbitMQ username.
  - `RABBIT_MQ_PASSWORD` � RabbitMQ password.
- **Service discovery**
  - `EUREKA_URI` � URL of the Eureka registry.

### notification-service/.env

Consumes events and sends emails.

- **RabbitMQ**
  - `RABBIT_MQ_HOST` � RabbitMQ host.
  - `RABBIT_MQ_PORT` � RabbitMQ port.
  - `RABBIT_MQ_USERNAME` � RabbitMQ username.
  - `RABBIT_MQ_PASSWORD` � RabbitMQ password.
- **Email / Brevo**
  - `BREVO_API_KEY` � API key for sending notification emails.
- **Service discovery**
  - `EUREKA_URI` � URL of the Eureka registry.

### eureka-server/application.yaml

- Configured to listen on port `8761` and act as a registry.
- Typically needs:
  - `EUREKA_SERVER_PORT` (or use default).

> The `.env` files in this project already demonstrate how these variables are wired; for security, replace any sample or hard-coded credentials with your own secrets before deploying.

---

## Tech Stack

### Frontend
- **React 19** with functional components and hooks.
- **TypeScript** for type safety in components and API layers.
- **Vite 7** for fast dev server and bundling.
- **React Router DOM 6/7** for SPA routing and nested route trees.
- **TanStack React Query 5** for fetching/caching appointments, services, etc.
- **Axios** for HTTP requests to the gateway.
- **Tailwind CSS 4** (via `@tailwindcss/vite`) for styling.
- **UI & utilities**:
  - Shadcn-style UI components (button, input, select, calendar, OTP input).
  - `lucide-react` and Font icons for visuals.
  - `react-toastify` for global notifications.
  - `date-fns` for date/time handling.
  - `rc-slider` for price filters.
  - `sweetalert2` for confirmation dialogs.

### Backend
- **Spring Boot 3.5.x** across all services.
- **Java 17+ / 24** as configured in `pom.xml`.
- **Spring Web** for REST APIs.
- **Spring Data JPA** + **PostgreSQL** for persistence.
- **Spring Security** + JWT for authentication/authorization.
- **Spring Cloud** (Gateway, Eureka) for routing and service discovery.
- **RabbitMQ** for asynchronous messaging between services.
- **Brevo (Sendinblue)** API for email notifications.
- **Cloudinary** for media storage.
- **Jakarta Validation** and **Spring Validation** for payload validation.
- **Lombok** for reducing boilerplate.

---

## Tests and Proof

Integration tests run against real PostgreSQL 16 and RabbitMQ 3.13 in Docker (`Testcontainers`). They use a throwaway database and a throwaway broker, never the `.env` database and never live Stripe.

```bash
cd booking-service
sh mvnw clean test
```

| Test | What it proves |
|---|---|
| `DoubleBookingTest` | Two bookings for the same slot at the same time → one row, one `DataIntegrityViolationException` |
| `IdempotencyTest` | Same `Idempotency-Key` twice → same answer, one row, one `startPayment` call; different body → `409` conflict |
| `OutboxRetryTest` | Broker failure keeps the outbox row `PENDING`, bumps `tries`, sets a future `nextAttemptAt`; when the broker works again the row becomes `SENT` |
| `PaymentWebhookTest` | Same `payment_intent.succeeded` event twice → payment `SUCCEEDED`, appointment `CONFIRMED`, one `stripe_event` row, one email event |
| `CancelFreesSlotTest` | Cancel a booking, book the same slot again → new booking is allowed, both rows kept |

Use `sh mvnw clean test` (with `clean`) so stale IDE-compiled classes in `target/` are removed first.

### Numbers

| Number | Value | How it is measured |
|---|---|---|
| Duplicate rate, same slot, parallel requests | **0** | `DoubleBookingTest` fires two parallel bookings at one slot: 1 row created, 1 rejected. Extra rows / requests = 0. |
| Bookings per second | not measured | Needs the running stack and a load script (e.g. `xargs -P` + `curl` or k6). Report successes / wall time with the conditions (clients, DB location). |
| Email delay p95 | not measured | Compare `booking_service.outbox_event.created_at` with `notification_service.processed_event.processed_at` (same id) over ~100 bookings, then take the 95th percentile. |

---

## Running the Project Locally

### Prerequisites
- Node.js and npm (or another Node package manager).
- Java 17+ (matching your Maven configuration).
- Maven (or the bundled `mvnw` wrapper).
- PostgreSQL instance(s) for the services.
- RabbitMQ instance.

### 1. Configure Environment Variables

1. Create `.env` files in each service directory (`user-service`, `booking-service`, `notification-service`, `gateway`, `frontend`) with the variables listed above.
2. Make sure all services point to the same Eureka and RabbitMQ instances.
3. Ensure `VITE_API_URL` in `frontend/.env` points to the running gateway (e.g. `http://localhost:8080`).

### 2. Start Backend Services with Docker Compose

```bash
cd apointy
docker compose up --build
```

This will build and start:
- eureka-server (registry)
- user-service
- booking-service
- notification-service
- gateway

### 3. Start the Frontend

```bash
cd frontend
npm install
npm run dev
```

Open the printed Vite dev server URL (usually `http://localhost:5173`) and the app will talk to the gateway via `VITE_API_URL`.

---

## Frontend Scripts

Inside `frontend/`:

- `npm run dev` � Start the Vite dev server.
- `npm run build` � Type-check and build the production bundle.
- `npm run lint` � Run ESLint across the codebase.
- `npm run preview` � Preview the production build locally.

---

This README documents the main features and the microservice infrastructure you built for **Apointy**, including how the services communicate and how to configure the required `.env` credentials.
