# FitSphere — System Architecture

## 1. Architecture Overview

FitSphere follows a client-server architecture with three main layers:

1. Frontend — React application.
2. Backend — Java Servlet application.
3. Database — MySQL database.

The frontend communicates with the backend through REST-style HTTP endpoints using JSON.

The backend processes requests, validates business rules, manages authentication and authorization, and communicates with MySQL through JDBC.

### General Architecture Diagram

```mermaid
flowchart TD
    V[Visitor]
    M[Member]
    A[Administrator]

    V --> FE
    M --> FE
    A --> FE

    FE[React Frontend<br/>Vite + React Router]
    FE -->|HTTP Requests / JSON<br/>Session Cookies| BE

    BE[Java Backend<br/>Servlets + Filters]
    BE --> DAO[DAO Layer<br/>JDBC + PreparedStatement]
    DAO --> DB[(MySQL Database<br/>7 Tables)]
```

## 2. Frontend Architecture

### 2.1 Technologies

The frontend uses:

- React.js
- JavaScript (not TypeScript)
- Vite
- React Router
- CSS
- Fetch API

### 2.2 Frontend Responsibilities

The frontend is responsible for:

- Displaying the user interface.
- Managing navigation between pages.
- Displaying different interfaces according to user roles.
- Handling user interactions and form inputs.
- Sending HTTP requests to the backend.
- Displaying data returned by the backend.
- Showing success and error messages.
- Maintaining frontend authentication state based on the backend session.

The frontend must not be responsible for enforcing critical security or business rules. These must always be checked by the backend.

### 2.3 Frontend Folder Structure

```text
frontend/
├── AGENTS.md
├── package.json
├── index.html
├── vite.config.js
├── vercel.json
├── .env.production
├── public/
└── src/
    ├── assets/
    │
    ├── components/
    │   ├── common/
    │   ├── visitor/
    │   ├── admin/
    │   └── member/
    │
    ├── features/
    │   ├── visitor/
    │   │   ├── pages/
    │   │   └── components/
    │   │
    │   ├── admin/
    │   │   ├── pages/
    │   │   └── components/
    │   │
    │   └── member/
    │       ├── pages/
    │       └── components/
    │
    ├── context/
    │   └── AuthContext.jsx
    │
    ├── services/
    │   ├── api.js
    │   ├── authService.js
    │   ├── userService.js
    │   ├── trainerService.js
    │   ├── planService.js
    │   ├── subscriptionService.js
    │   ├── paymentService.js
    │   ├── classService.js
    │   ├── bookingService.js
    │   └── assistantService.js
    │
    ├── hooks/
    ├── utils/
    │   ├── format.js
    │   └── gym.js
    │
    ├── routes/
    │   └── ProtectedRoute.jsx
    │
    ├── App.jsx
    ├── main.jsx
    └── index.css
```

### 2.4 Frontend Organization

**components/common/**
Reusable interface components shared across roles (Header, Sidebar, Buttons, Form controls, Badges, Modals, Loading indicators).

**features/visitor/**
Public pages and components (Homepage, Trainers, Plans, Public Classes, Login).

**features/admin/**
Administrator pages and components (Admin Dashboard, Member CRUD, Trainer CRUD, Plan CRUD, Subscription & Payment Management, Class CRUD, Booking Oversight).

**features/member/**
Member pages and components (Member Dashboard, Profile with self-service name/phone/password editing, Subscription view, Classes, My Bookings history).

**context/**
Shared React context, managing session authentication state through `AuthContext.jsx`.

**services/**
Dedicated API service modules mapping to application domains:
- `api.js`: Base fetch client configuring base URL, JSON headers, and `credentials: "include"`.
- `authService.js`: Login, logout, session check.
- `userService.js`: Admin member management & profile operations.
- `trainerService.js`: Public trainer listing and admin trainer CRUD.
- `planService.js`: Public plans and admin plan CRUD.
- `subscriptionService.js`: Subscription assignment, renewal, and member subscription status.
- `paymentService.js`: Admin manual payment audit and history retrieval. (Payment creation is handled atomically via `userService.js` and `subscriptionService.js`).
- `classService.js`: Public/member schedules and admin class CRUD.
- `bookingService.js`: Member booking/cancellation and admin booking oversight.

**routes/**
Client-side route protection using `ProtectedRoute.jsx`.

## 3. Backend Architecture

### 3.1 Technologies

- Java 17
- Jakarta Servlet 6.0 (`jakarta.servlet.*`)
- JDBC with MySQL Connector/J
- Apache Tomcat 10.1
- Maven
- Gson
- BCrypt

### 3.2 Backend Responsibilities

- Receiving and validating HTTP requests.
- Authenticating users and managing HTTP sessions.
- Enforcing role-based authorization (`PUBLIC`, `MEMBER`, `ADMIN`).
- Enforcing business rules (dynamic subscription validity, bookable future classes, capacity checks, soft delete).
- Executing database operations using `PreparedStatement` and managing transactions.
- Returning standardized JSON responses.

### 3.3 Backend Folder Structure

```text
backend/
├── AGENTS.md
├── pom.xml
├── Dockerfile
├── api-tests/
│   └── run.mjs
└── src/
    └── main/
        ├── java/
        │   └── com/fitsphere/
        │       ├── model/
        │       ├── dao/
        │       ├── service/
        │       ├── servlet/
        │       ├── config/
        │       ├── filter/
        │       └── util/
        │
        └── webapp/
            ├── META-INF/
            │   └── context.xml
            └── WEB-INF/
                └── web.xml
```

### 3.4 Backend Layers

#### Model Layer
Plain Java Objects (POJOs) representing the 7 database entities:
- `User`
- `Trainer`
- `MembershipPlan`
- `Subscription`
- `GymClass`
- `Booking`
- `Payment`

#### DAO Layer
Data Access Objects executing SQL via `PreparedStatement`:
- `UserDAO`
- `TrainerDAO`
- `MembershipPlanDAO`
- `SubscriptionDAO`
- `GymClassDAO`
- `BookingDAO`
- `PaymentDAO`

#### Servlet Layer
HTTP request controllers dispatching actions and serializing JSON via Gson:
- `AuthServlet` (`/api/auth/*`)
- `UserServlet` (`/api/users/*`, `/api/admin/members/*`)
- `TrainerServlet` (`/api/trainers/*`)
- `PlanServlet` (`/api/plans/*`)
- `SubscriptionServlet` (`/api/subscriptions/*`)
- `PaymentServlet` (`/api/payments/*` — handles administrative payment retrieval and audit queries)
- `GymClassServlet` (`/api/classes/*`)
- `BookingServlet` (`/api/bookings/*`)
- `AssistantServlet` (`/api/assistant/*`)

#### Service Layer (AI Integration)
Isolated from core business DAOs and servlets:
- `GeminiConfig` (`config/`): Loads `GEMINI_API_KEY`, `GEMINI_MODEL`, `GEMINI_TIMEOUT_SECONDS`, and rate-limit settings from environment variables.
- `AssistantContextService`: Reads verified member-scoped subscription/booking records and public class/plan/trainer catalog before external API calls.
- `GeminiPromptBuilder`: Defines FitSphere's virtual fitness assistant persona and strict safety boundaries.
- `GeminiClientService`: Executes server-side `POST` requests to the Google Gemini API with timeouts and safe error mapping.

#### Config Layer
Database connection pool and configuration (`DatabaseConfig.java` / `DatabaseConnection.java`):
- Required environment variables: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.
- Read configuration using `System.getenv(...)`. Variables may be configured via workstation environment variables or Apache Tomcat's `bin/setenv.bat` (Windows) / `bin/setenv.sh` (Linux).
- If any required environment variable is missing or blank, `DatabaseConfig` must immediately throw a descriptive `IllegalStateException` (e.g., `"Missing required database environment variable: DB_PASSWORD"`).
- Never use hardcoded database credentials or default passwords.
- Provides thread-safe JDBC connections closed via try-with-resources. `DatabaseConnection` keeps a small pool (at most 10 connections); closing a connection rolls back any open transaction and returns it to the pool.
- Optional environment variables, all with defaults suited to local development:
  - `APP_TIMEZONE` (default `Africa/Tunis`): the gym's time zone. Each database session is set to it, so `CURRENT_DATE` and `CURRENT_TIME` in validity and booking rules mean the gym's local date and time wherever the servers run.
  - `CORS_ALLOWED_ORIGINS` (default `http://localhost:3000`): comma-separated list of origins accepted by `CorsFilter`.
  - `DB_AUTO_INIT` (default `false`) and `DB_SCRIPTS_DIR`: when enabled, `schema.sql` then `seed.sql` are executed at startup if the `users` table is empty. Used by the hosted deployment.

#### Filter Layer
Cross-cutting HTTP filters:
- `AuthFilter`: Enforces session validation and role authorization (`PUBLIC`, `MEMBER`, `ADMIN`), blocking unauthorized access before reaching servlets.
- `CorsFilter`: Configured for decoupled frontend-backend communication:
  - `Access-Control-Allow-Origin: http://localhost:3000`
  - `Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS`
  - `Access-Control-Allow-Headers: Content-Type, Accept`
  - `Access-Control-Allow-Credentials: true`
  - Intercepts and immediately answers HTTP `OPTIONS` preflight requests with `200 OK` and an empty body.
  - The allowed origin list can be extended with `CORS_ALLOWED_ORIGINS`.

#### Util Layer
- `PasswordUtil`: BCrypt hashing and verification. Enforces minimum 6-character length without whitespace.
- `JsonUtil`: Standardized JSON serialization using Gson adhering to `docs/API_CONTRACT.md`.

## 4. Workflows & Communication

### 4.1 Login Workflow

```mermaid
sequenceDiagram
    participant U as User
    participant F as React Frontend
    participant B as Java Backend
    participant D as MySQL

    U->>F: Enter email and password
    F->>B: POST /api/auth/login
    B->>D: Find user by email
    D-->>B: User record and BCrypt hash
    B->>B: Verify password with BCrypt
    B->>B: Create HTTP session
    B-->>F: Return user info and session cookie
    F-->>U: Navigate to dashboard
```

### 4.2 Class Booking Workflow

```mermaid
sequenceDiagram
    participant M as Member
    participant F as React Frontend
    participant B as Java Backend
    participant D as MySQL

    M->>F: Click Book Class
    F->>B: POST /api/bookings { classId }
    B->>B: Begin Transaction
    B->>D: 1. Lock Class Row (SELECT ... FOR UPDATE)
    B->>D: 2. Check active subscription (status=ACTIVE & valid dates)
    B->>D: 3. Check class bookability (SCHEDULED & future date/time)
    B->>D: 4. Check no existing active booking by this member
    B->>D: 5. Check active bookings count < capacity
    B->>D: 6. INSERT new booking record (status=BOOKED)
    B->>D: 7. COMMIT transaction
    B-->>F: Return 201 Created JSON
    F-->>M: Confirm booking & update schedule
```

Locking the class row **first** serializes concurrent requests for that class, preventing race conditions, double-bookings, and capacity overages.

## 5. Deletion & Data Integrity Policy (Soft Delete)

- **Members:** Soft deleted by setting `account_status = 'INACTIVE'`. Physical deletion is blocked to preserve historical subscriptions, bookings, and payments.
- **Trainers:** Soft deleted by setting `is_active = FALSE`.
- **Plans:** Soft deleted by setting `is_active = FALSE`.
- **Bookings:** Cancellation sets `status = 'CANCELLED'`. Never physically deleted.

## 6. Authentication and Authorization Architecture

- **Session-Based:** Handled via Jakarta `HttpSession`.
- **Session Identity (`/auth/me` vs `/users/me`):**
  - `GET /api/auth/me` is universally accessible to both `MEMBER` and `ADMIN`. It is used by both Member and Administrator dashboards upon page load/refresh to retrieve authenticated user details (`id`, `fullName`, `email`, `role`, `accountStatus`).
  - `GET /api/users/me` is dedicated exclusively to Member profile self-service. Administrator accounts do not have member profiles and manage their session identity via `/auth/me`.
- **CORS Credentials:** Client requests send session cookies via `credentials: "include"`.
- **Password Security:** Hashes stored using BCrypt. Mandatory password change on first login is not required; password changes occur via self-service profile endpoint (`PUT /api/users/me/password`).
- **Backend Authorization:** Role check (`ADMIN`, `MEMBER`) validated on the server for all protected endpoints.

## 7. Deployment Topology

Local development uses two origins (`http://localhost:3000` for Vite, `http://localhost:8080` for Tomcat) connected through CORS, as described above.

In the hosted deployment (`docs/DEPLOYMENT.md`) the browser talks to a single origin. The frontend is built with `VITE_API_BASE_URL=/api`, and `frontend/vercel.json` forwards `/api/*` to the backend's `/fitsphere/api/*`. The `JSESSIONID` cookie is therefore a first-party cookie of the site (path `/`, `HttpOnly`, `SameSite=Lax`), and no cross-site cookie configuration is needed. The backend itself is unchanged between the two setups.

Sessions are held in Tomcat's memory. A backend restart ends active sessions; users log in again.

## 8. Related Documentation

| Document | Purpose |
|---|---|
| `PROJECT_CONTEXT.md` | Central project overview |
| `PROJECT_REQUIREMENTS.md` | Functional and non-functional requirements |
| `DATABASE_SCHEMA.md` | Database design |
| `API_CONTRACT.md` | API endpoints and data formats |
| `DEVELOPMENT_WORKFLOW.md` | Team responsibilities and collaboration |
| `TASKS.md` | Development task breakdown |
| `DEPLOYMENT.md` | Hosting steps and deployment topology |
