# Intelligent Banking System

An authenticated full-stack banking platform built with Spring Boot and React. The application supports account management, deposits, withdrawals, transfers, transaction history, administrator controls, and explainable transaction-anomaly detection.

## Features

- JWT-based authentication with access and refresh tokens
- Role-based authorization for administrator endpoints
- Account, profile, and transaction-history access is restricted to the owning user; administrators retain cross-user access
- User registration, login, profile viewing, and profile updates
- Bank account creation and account-status management
- Deposits, withdrawals, and transfers
- Four transaction types:
  - `DEPOSIT`
  - `WITHDRAW`
  - `TRANSFER_OUT`
  - `TRANSFER_IN`
- Validation for non-positive and non-finite amounts, inactive accounts, insufficient balances, and daily transfer limits
- Default daily transfer limit of ₹100,000 per account
- Paginated transaction history with incoming and outgoing transaction views
- Administrator operations for users, accounts, statistics, account state, and daily-limit resets
- Explainable anomaly detection based on:
  - unusually large outgoing transactions,
  - repeated outgoing activity within one hour,
  - transaction size relative to account balance, and
  - daily transfer-limit usage
- Prioritized administrator anomaly queue with risk scores and contributing factors
- Administrator anomaly approval/freezing with reviewer and timestamp audit fields
- Frozen-account transaction blocks and administrator status toggles
- Optional Groq AI case briefs for high-priority anomalies, with deterministic fallback when unavailable
- OpenAPI documentation through Swagger UI
- Automated backend and frontend validation through GitHub Actions

## Technology Stack

### Backend

- Java 21
- Spring Boot 4
- Spring Web MVC
- Spring Data JPA / Hibernate
- Spring Security
- JSON Web Tokens with JJWT
- MySQL
- H2 for tests
- Springdoc OpenAPI
- Maven

### Frontend

- React
- Vite
- React Router
- Axios
- ESLint

## Architecture

The application uses a layered backend: REST controllers handle HTTP requests, services implement application rules, and Spring Data repositories persist entities through JPA/Hibernate.

```mermaid
flowchart LR
    Browser["React frontend"] -->|HTTP / JSON + JWT| Filter["Spring Security JWT filter"]
    Filter --> Controller["REST controllers"]
    Controller --> Service["Application services"]
    Service --> Authorization["Role and ownership checks"]
    Service --> Repository["Spring Data JPA repositories"]
    Repository --> ORM["JPA / Hibernate"]
    ORM --> Database[("MySQL")]
    ORM -. "test profile" .-> H2[("H2 in-memory database")]
```

### Transfer processing

`TransactionService` runs deposit, withdrawal, and transfer operations inside Spring transactions. For a transfer, it validates the request and sender's ownership, checks both accounts are active, then updates both balances and the sender's daily usage. It records outgoing and incoming transaction entries in the same transaction, so a persistence failure rolls back the balance changes and records together. The H2 persistence tests verify both a committed transfer and rollback when the incoming record cannot be inserted.

### Security and design decisions

- The API is stateless and authenticates requests with JWTs. Role checks protect administrator endpoints; service-level ownership checks restrict users to their own accounts and profiles, while administrators can access across users.
- Account balances, transaction amounts, and recorded before/after balances currently use Java `Double`, not `BigDecimal`. This is a known limitation because binary floating-point is not exact decimal money arithmetic.
- Transfers use a database transaction for atomicity, but there is no explicit account-row lock or optimistic version check to protect against concurrent balance updates.
- Transaction references identify recorded transactions; transfer requests do not include an idempotency key, so retry deduplication is not implemented.

## Project Structure

```text
Intelligent-Banking-System/
├── .github/workflows/ci.yml
├── frontend/
│   ├── public/
│   ├── src/
│   │   ├── components/
│   │   ├── context/
│   │   ├── services/
│   │   └── styles/
│   ├── package.json
│   └── package-lock.json
├── src/
│   ├── main/
│   │   ├── java/com/banking/
│   │   │   ├── config/
│   │   │   ├── controller/
│   │   │   ├── dto/
│   │   │   ├── entity/
│   │   │   ├── exception/
│   │   │   ├── security/
│   │   │   ├── services/
│   │   │   └── BankingApplication.java
│   │   └── resources/
│   └── test/
├── pom.xml
├── mvnw
└── mvnw.cmd
```

## Prerequisites

- Java 21
- MySQL 8 or a compatible MySQL server
- Node.js 20 or later
- npm

## Database Setup

Create the application database in MySQL:

```sql
CREATE DATABASE intelligent_banking_db;
```

Do not commit real database credentials or JWT secrets. The local backend configuration file is intentionally ignored by Git.

Set the following environment variables before starting the backend:

```powershell
$env:DB_URL = "jdbc:mysql://localhost:3306/intelligent_banking_db"
$env:DB_USER = "root"
$env:DB_PASSWORD = "your-database-password"
$env:JWT_SECRET = "replace-with-a-secure-secret-at-least-256-bits-long"
$env:AI_API_KEY = "your-groq-api-key"
$env:AI_MODEL = "openai/gpt-oss-120b"
```

`AI_API_KEY` is optional; when it is missing or Groq is unavailable, case briefs
use the deterministic risk factors. `AI_MODEL` defaults to
`openai/gpt-oss-120b`.

The example configuration is available at:

```text
src/main/resources/application.properties.example
```

For local development, copy the example to
`src/main/resources/application.properties` (this local file is ignored by Git)
and set the admin properties there:

```properties
app.admin.email=admin@example.com
app.admin.password=replace-with-a-strong-admin-password
```

On startup, the backend creates an initial `ADMIN` user if both properties are
set and that email is not already registered. The password is stored as a
BCrypt hash. If either property is blank, admin seeding is skipped. If the
email already belongs to a user, the seeder skips it rather than changing that
user's role. Admins sign in through the same login page as other users. Never
commit real admin credentials.

### Isolated manual-test database

Manual test fixtures use the separate `intelligent_banking_test_db` schema on
local MySQL, never the `intelligent_banking_db` production/default schema. The
test profile uses a dedicated MySQL account with access only to the test schema.
Create it in MySQL Workbench or a MySQL shell:

```sql
CREATE DATABASE IF NOT EXISTS intelligent_banking_test_db
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'bankhub_test'@'localhost' IDENTIFIED BY 'your-test-database-password';
GRANT ALL PRIVILEGES ON intelligent_banking_test_db.* TO 'bankhub_test'@'localhost';
```

Copy `src/main/resources/application-testdata.properties.example` to
`src/main/resources/application-testdata.properties` and set its database
password, JWT signing secret, admin password, and three user passwords. The
profile file is ignored by Git. Start the app with the test profile:

```powershell
$env:SPRING_PROFILES_ACTIVE = "testdata"
.\mvnw.cmd spring-boot:run
```

The test-data seeder runs only under this profile and refuses to seed unless
the configured JDBC URL is exactly the local `intelligent_banking_test_db`
schema. It creates the three requested regular users, active accounts, deposits,
withdrawals, and paired transfers; the activity includes an anomaly-queue
example. It also seeds the configured test admin. Passwords are BCrypt-hashed.
The seeder is idempotent and skips the fixture set after the users have been
created.

The backend listens on port `8080` by default.

## Run the Backend

From the repository root:

### Windows

```powershell
.\mvnw.cmd spring-boot:run
```

### Linux or macOS

```bash
chmod +x ./mvnw
./mvnw spring-boot:run
```

The backend is available at:

```text
http://localhost:8080
```

## Run the Frontend

Open a second terminal:

```powershell
cd frontend
npm install
npm run dev
```

Vite prints the local frontend URL when it starts, normally:

```text
http://localhost:5173
```

The frontend API client expects the backend at:

```text
http://localhost:8080/api
```

## API Overview

All API routes use the `/api` prefix.

### Authentication

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/api/auth/register` | Register a user |
| `POST` | `/api/auth/login` | Authenticate a user |
| `POST` | `/api/auth/refresh` | Refresh an access token |

### User Profile

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/user/profile/{userId}` | Retrieve a user profile |
| `PUT` | `/api/user/profile/{userId}` | Update a user profile |

### Accounts and Transactions

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/api/accounts` | Create an account |
| `GET` | `/api/accounts/{id}` | Retrieve an account |
| `GET` | `/api/accounts/user/{userId}` | List a user's accounts |
| `POST` | `/api/accounts/deposit` | Deposit funds |
| `POST` | `/api/accounts/withdraw` | Withdraw funds |
| `POST` | `/api/accounts/transfer` | Transfer funds |
| `GET` | `/api/accounts/{id}/transactions` | List account transactions |
| `GET` | `/api/accounts/{id}/transactions/outgoing` | List outgoing transactions |
| `GET` | `/api/accounts/{id}/transactions/incoming` | List incoming transactions |
| `GET` | `/api/accounts/transaction/{transactionRef}` | Retrieve transaction details |

### Administrator Operations

Administrator endpoints are protected by role-based authorization.

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/admin/users` | List users |
| `GET` | `/api/admin/accounts` | List accounts |
| `GET` | `/api/admin/transactions` | List transactions |
| `GET` | `/api/admin/statistics` | Retrieve system statistics |
| `POST` | `/api/admin/users/{userId}/disable` | Disable a user |
| `POST` | `/api/admin/users/{userId}/lock` | Lock a user |
| `POST` | `/api/admin/accounts/{accountNumber}/freeze` | Freeze an account |
| `POST` | `/api/admin/accounts/{accountNumber}/unfreeze` | Unfreeze an account |
| `PATCH` | `/api/admin/accounts/{id}/status` | Set account status to `ACTIVE` or `FROZEN` |
| `POST` | `/api/admin/accounts/{accountNumber}/close` | Close an account |
| `POST` | `/api/admin/reset-daily-limits` | Reset daily transfer usage |
| `GET` | `/api/admin/insights/anomaly-queue` | Retrieve explainable anomaly items |
| `POST` | `/api/admin/anomalies/{id}/approve` | Approve a flagged transaction |
| `POST` | `/api/admin/anomalies/{id}/freeze` | Freeze its source account and mark it reviewed |
| `POST` | `/api/admin/anomalies/{id}/case-brief` | Generate a case brief for a `HIGH` priority anomaly |

## API Documentation

With the backend running, open:

```text
http://localhost:8080/swagger-ui.html
```

The OpenAPI JSON document is available at:

```text
http://localhost:8080/api-docs
```

## Testing and Validation

### Backend

Run the backend test suite:

```powershell
.\mvnw.cmd clean test
```

Backend tests use the test profile and H2, so a running MySQL server is not required for the test command.

### Frontend

Run frontend linting and the production build:

```powershell
cd frontend
npm ci
npm run lint
npm run build
```

## Continuous Integration

The workflow in `.github/workflows/ci.yml` runs on pushes to `main` and pull requests targeting `main`.

The backend job:

1. Sets up Java 21.
2. Makes the Maven wrapper executable.
3. Runs backend tests and the Maven package lifecycle.

The frontend job:

1. Sets up Node.js 20.
2. Installs the locked npm dependency tree with `npm ci`.
3. Runs ESLint.
4. Builds the production frontend bundle.

## Git Workflow

Feature development follows a pull-request workflow:

```text
main
  └── feature/<feature-name>
```

Create a feature branch from the latest `main`, make focused changes, run the relevant validation commands, commit the feature, push the branch, and open a pull request into `main`.

Example:

```powershell
git switch main
git pull origin main
git switch -c feature/account-improvements

# Make and validate changes
git add <specific-files>
git commit -m "feat: describe the feature"
git push -u origin feature/account-improvements
```

## Security Notes

- Never commit `application.properties` containing real credentials.
- Never commit `.env` files or production secrets.
- Use a strong randomly generated JWT secret outside source control.
- Use HTTPS and secure secret storage when deploying the application.
- Review authorization rules whenever adding a new protected endpoint.
