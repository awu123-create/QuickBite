# QuickBite — Food Ordering & Real-Time Delivery Platform

**English** | [简体中文](./README.zh-CN.md)

Course project for **Database Systems (1500370003)** — a full-stack food ordering and real-time fulfilment web application backed by **MySQL 8.4 LTS** and **MinIO**.

![QuickBite Core Workflow](./docs/assets/core-workflow.png)

## Tech Stack

- **Frontend**: Vue 3, Vue Router 4, Tailwind CSS 4, custom CSS/JS, built-in `EN | 中文` UI toggle (default `EN`), native `EventSource` (SSE)
- **Backend**: Java 21, Spring Boot 3.5 (`Spring Web`, `JdbcClient` explicit native SQL, `SseEmitter`, `BCrypt` + `HttpSession` cookie auth)
- **Relational Database**: MySQL 8.4 LTS (`mysql:8.4`, 14 normalized business tables, native `INTERSECT` / `EXCEPT`, 9 complex SQL query categories)
- **Object Storage**: MinIO (`minio/minio`, S3-compatible media & rich-content storage; MySQL stores URL metadata only)
- **Data Modeling & Ops**: PowerDesigner / ERwin (LDM & PDM), Docker Compose

## Documentation

- **Project Plan, 4-Person Team Split & Development Conventions**: [docs/PROJECT_SPEC.md](./docs/PROJECT_SPEC.md) ([中文版](./docs/PROJECT_SPEC.zh-CN.md))
