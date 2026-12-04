# Intelligent Banking System (BankHub)

A full-stack banking platform with role-based access control, idempotent transaction processing, deterministic anomaly risk scoring, and Groq-powered AI insights—built with a minimalist **Obsidian Private** UI.

**Tech Stack:** Java 21 · Spring Boot · Spring Security (JWT) · MySQL 8.0 · React · Vite · Groq API (`openai/gpt-oss-120b`)

---

## Screenshots

| ![Dashboard](./frontend/public/screenshots/Dashboard.png) | ![Step-Up Modal](./frontend/public/screenshots/stepu-up-modal.png) | ![Admin Audit](./frontend/public/screenshots/admin-audit.png) |

---

## Engineering & Security Highlights

* **Idempotency-Key Protection:** Supports optional `Idempotency-Key` headers across `POST /api/accounts/deposit`, `POST /api/accounts/withdraw`, and `POST /api/accounts/transfer`—replaying stored responses on retries to prevent duplicate balance mutations and returning `409 Conflict` if a request with the same key is still in flight.
* **Step-Up Authentication:** High-value transfers (`≥ ₹25,000` or `≥ 80%` of remaining daily transfer limit) require password re-verification against the user's `PasswordEncoder` hash before execution.
* **Transactional State Guards:**
  * Enforces `403 Forbidden` blocks on withdrawals, transfers (both source and destination), and deposits for `FROZEN` accounts.
  * Prevents administrators from freezing already-closed accounts (`409 Conflict` guard).
* **Daily Transfer Limit:** Accounts have a daily transfer limit of **₹100,000**.
* **Actionable Anomaly Queue:** Deterministic risk scoring considers transaction amount relative to the outgoing average, multiple outgoing transactions within one hour, transactions at least 50% of the account balance, and use of at least 80% of the daily transfer limit. Flagged activity enters a `PENDING_REVIEW` / `APPROVED` / `FROZEN` workflow. Freezing an anomaly transactionally freezes the source account.
* **Resilient AI Integration (Groq):** Generates `HIGH`-priority admin case briefs and user-facing **Ledger Insights** via `openai/gpt-oss-120b`, with deterministic fallbacks if the API key is missing, rate-limited (`429`), or times out.

---

## API Overview

| Domain | Key Endpoints | Access |
| :--- | :--- | :--- |
| **Auth** | `POST /api/auth/register`, `POST /api/auth/login` | Public |
| **Accounts & Insights** | `GET /api/accounts/**`, `GET /api/accounts/insights` | `USER` |
| **Transactions** | `POST /api/accounts/deposit`, `/withdraw`, `/transfer` | `USER` |
| **Admin Accounts** | `GET /api/admin/accounts`, `PATCH /api/admin/accounts/{id}/status` | `ADMIN` |
| **Admin Anomalies** | `POST /api/admin/anomalies/{id}/approve`, `/freeze`, `/case-brief` | `ADMIN` |

---

## Local Setup

### Prerequisites
- Java 21 and Maven
- Node.js 20+ and npm
- MySQL 8.0

### 1. Clone
```bash
git clone https://github.com/GaganBabu1/Intelligent-Banking-System.git
cd Intelligent-Banking-System
```

### 2. Configure
Copy `src/main/resources/application.properties.example` to `src/main/resources/application.properties` and set:
```properties
spring.datasource.url=jdbc:mysql://localhost:3306/bankhub
spring.datasource.username=root
spring.datasource.password=your_mysql_password
app.jwtSecret=your_64_byte_secret_key
app.ai.api-key=your_groq_api_key
app.ai.model=openai/gpt-oss-120b
```
`app.ai.api-key` is optional. Without it, insights fall back to deterministic summaries.

### 3. Run
```bash
mvn spring-boot:run
cd frontend && npm install && npm run dev
```

<<<<<<< HEAD
### 4. Test
```bash
mvn test
```
=======
### 3. Run Frontend
cd frontend
npm install
npm run dev

### 4 Testing 
The backend includes 61 automated JUnit/MockMvc tests covering ownership authorization, frozen/closed account state-machine guards, Idempotency-Key deduplication, step-up password verification, and Groq fallback resilience.

mvn test
>>>>>>> 71248ba13c1a184a0bc815123d74b00ccc6393ae
