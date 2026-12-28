# QuickBite — Food Ordering & Real-Time Delivery Platform

**English** | [简体中文](./README.zh-CN.md)

Course project for **Database Systems (1500370003)** — a full-stack food ordering, two-step cashier checkout, real-time fulfilment, and store operational analytics web application backed by **MySQL 8.4 LTS** and **MinIO**.

![QuickBite Core Workflow](./docs/assets/core-workflow.png)

## Tech Stack

- **Frontend**: Vue 3, TypeScript, Vue Router 4.6, TanStack Vue Query 5, Vercel UI SDK (`@ui-sdk/vue`), Tailwind CSS 4, custom CSS, built-in `EN | 中文` UI toggle (default `EN`), native `EventSource` (SSE)
- **Backend**: Java 21, Spring Boot 3.5 (`Spring Web`, `JdbcClient` explicit native SQL, `Flyway` database migrations, `ApplicationEvent` domain events decoupling `SseEmitter`, `BCrypt` + `HttpSession` cookie auth, unified `{ code, message, data }` REST envelope)
- **Relational Database**: MySQL 8.4 LTS (`mysql:8.4`, 13 3NF-normalized business tables, `VARCHAR(32) + CHECK` domain constraints, native `INTERSECT` / `EXCEPT`, covering all 9 complex SQL query categories)
- **Object Storage**: MinIO (`cgr.dev/chainguard/minio`, stateless S3-compatible media storage for dish photos and multi-image reviews; the backend creates the configured bucket on first upload and MySQL stores URL/key metadata only)
- **Forward Data Modeling & Ops**: Navicat Data Modeler (PowerDesigner / ERwin compatible: LDM → 3NF → PDM → 3-part DDL), Docker Compose

## Documentation

- **Scope Boundaries, Closed Decisions, 13-Table Schema, 4-Person Team Split & Development Conventions**: [docs/PROJECT_SPEC.md](./docs/PROJECT_SPEC.md) ([中文版](./docs/PROJECT_SPEC.zh-CN.md))

## Android APKs

The Android project uses Capacitor and builds three role-specific debug APKs from one Android project:

- `com.quickbite.customer`
- `com.quickbite.courier`
- `com.quickbite.merchant`

Each APK loads the same frontend from `CAPACITOR_SERVER_URL`, keeping `/api`, session cookies, and SSE on one origin. For a physical device, use the host machine's LAN address, for example:

```bash
make android-debug CAPACITOR_SERVER_URL=http://192.168.1.10:5173
```

Outputs are written under `frontend/android/app/build/outputs/apk/{customer,courier,merchant}/debug/`. The local environment requires Android SDK API 37.
