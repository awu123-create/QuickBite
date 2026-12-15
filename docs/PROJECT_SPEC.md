# QuickBite Food Delivery Platform · Project Plan & Development Spec

**English** | [简体中文](./PROJECT_SPEC.zh-CN.md) · [Back to Repository Home](../README.md)

---

## 1. Core Workflow Diagram

![QuickBite Core Workflow and 4-Person Vertical Split](./assets/core-workflow.png)

---

## 2. Selected Tech Stack

| Layer | Choice | Purpose & Rationale |
|---|---|---|
| **Frontend** | Vue 3 + Vue Router 4 + Tailwind CSS 4 + Plain CSS/JS | SPA keeping custom CSS components and native validation; built-in `EN \| 中文` UI dictionary toggle (**default `EN`**) |
| **Backend** | Java 21 + Spring Boot 3.5 (Spring Web + `JdbcClient`) | Explicit native SQL mapped to Java `record` types without ORM query black boxes |
| **Authentication** | `BCrypt` + Spring `HttpSession` (`HttpOnly; SameSite=Lax` Cookie) | Automatically carried by both `fetch` requests and native browser `EventSource` over same-origin proxy |
| **Real-Time Push** | Spring `SseEmitter` + Native Browser `EventSource` (SSE) | Live server-to-client push for customer order tracking, merchant incoming orders, and courier ready pool |
| **Relational DB** | MySQL 8.4 LTS (Docker `mysql:8.4`, `InnoDB`, `utf8mb4`) | Stores 14 normalized business tables, short review summaries, and media URL metadata; native `INTERSECT` / `EXCEPT` |
| **Object Storage** | MinIO (Docker `minio/minio`, S3-compatible) | Stores uploaded merchant dish images, customer review photos, and rich-text attachments |
| **Modeling & Ops** | PowerDesigner / ERwin + Docker Compose | Produces LDM / PDM and 3-part MySQL DDL; one-command startup for `mysql:8.4` and `minio` |

---

## 3. Four-Person Team Split

| Member | End-to-End Business Flow | Exclusive Frontend Routes | Exclusive Backend Modules & Write-Owned Tables | Modeling & Course Deliverables |
|---|---|---|---|---|
| **Member 1**<br>Auth & Menu Admin | Registration, login & session auth → Customer profile & address book → Merchant category & dish CRUD (MinIO upload) | `/login`<br>`/profile`<br>`/merchant/menu` | **Modules**: `AuthController`, `AddressController`, `CatalogController`, `MerchantMenuController`, `AuthService`, `StorageService`<br>**Owned Tables (7)**: `app_user`, `customer_address`, `restaurant`, `branch`, `staff`, `menu_category`, `menu_item` | • User Management (10 pts) & Full Entity CRUD (10 pts)<br>• English Report Part 1 (Requirements Analysis & Use Cases, 10 pts) |
| **Member 2**<br>Ordering & Checkout | Home restaurant/dish search → Branch menu card stepper ⇄ Cart checkout → Payment transaction → Order history | `/`<br>`/branches/:id`<br>`/cart`<br>`/orders` | **Modules**: `CartController`, `OrderController`, shared `OrderStateService`<br>**Owned Tables (4)**: `cart_item` (with `branch_id`), `orders`, `order_item`, `payment` | • Atomic order + line items + payment + cart clear transaction & price snapshot<br>• English Report Architecture & Transaction Design section |
| **Member 3**<br>SSE Fulfilment & Review | Merchant live order prep → Courier live dispatch → Customer SSE timeline & rider mini-map → Post-delivery review (MinIO media) | `/merchant/orders`<br>`/courier`<br>`/orders/:id` | **Modules**: `MerchantOrderController`, `CourierController`, `ReviewController`, `SseHub`<br>**Owned Tables (3)**: `courier`, `delivery`, `review` | • 3-role live fulfilment demo (10 pts) & atomic rider claim<br>• English Report UI/UX section + Presentation Slides (PPT, 10 pts) |
| **Member 4**<br>DB Modeling & 9 SQL Labs | LDM/PDM modeling & 3NF derivation → 3-part MySQL DDL & English seed data → 9-category complex SQL analytics lab | `/stats` | **Modules**: `StatsController`<br>**Table Access**: Read-only across all 14 tables (zero business table writes); sole steward of `schema.sql` & `seed.sql` | • LDM + 3NF + PDM (30 pts)<br>• 3-part DDL + 9 SQL query categories (30 pts)<br>• English Report Parts 2 & 3 + Final Report Integration |

*Note: The Group Leader verifies the complete package (English Report with signed cover sheet attachment, source code, and English PPT) and submits `TeamName_AssignmentName.zip` before the deadline.*

---

## 4. Development Conventions

### 1. Ownership & Storage Boundaries
- **Single Route & Table Owner**: Each member edits only their assigned `View.vue` files and `Controller` classes, and executes `INSERT / UPDATE / DELETE` only on their write-owned tables; cross-domain reads use read-only `JOIN` queries.
- **Single Order Status Transition Entry**: Post-payment status transitions (`PAID → PREPARING → READY → DELIVERING → DELIVERED`) must go through `OrderStateService`; direct external `UPDATE orders SET status = ...` statements are prohibited.
- **Relational vs. Object Storage Seam**: Dish photos, review images, and rich-text objects are uploaded to MinIO via `POST /api/files`. MySQL columns (`menu_item.image_url`, `review.media_url`) store object URL/key metadata only — never `BLOB` payloads.

### 2. Database DDL, SQL & Seed Data
- **Three-Part MySQL DDL**: `db/schema.sql` (maintained by Member 4) is structured into separated `CREATE TABLE`, `ALTER TABLE` (primary keys, foreign keys, `UNIQUE` and `CHECK` constraints), and `CREATE INDEX` sections matching PowerDesigner / ERwin PDM output.
- **Explicit Native SQL & Transactions**: All queries use readable native SQL via `JdbcClient`; courier order claiming must use a single conditional `UPDATE ... WHERE courier_id IS NULL AND status = 'WAITING'` checking `rowsAffected == 1`, and multi-table writes must be annotated with `@Transactional`.
- **English Seed & Static Fallback**: `db/seed.sql` uses English names and reviews, timestamps anchored to `NOW() - INTERVAL ...`, full-branch order coverage so the Division Query always returns non-empty rows, and bundled static fallback image paths so read-only views and SQL labs work even without MinIO running.

### 3. Authentication & Real-Time SSE
- **Snapshot + Post-Commit Stream**: Live views fetch an initial REST `GET` snapshot on mount and subscribe via native `new EventSource('/api/...')` (re-fetching the snapshot on reconnect).
- **After-Commit Push Only**: All SSE broadcasts must fire strictly after database transaction commit via `@TransactionalEventListener(phase = AFTER_COMMIT)` to prevent dirty or premature reads.

### 4. Internationalization & Bilingual Documentation
- **UI Dictionary Toggle**: All static UI labels, buttons, table headers, status badges, and SQL category titles support `EN | 中文` switching with **`EN` as the default language**.
- **Single-Source Bilingual Docs**: Root `README.md` / `README.zh-CN.md` and `docs/PROJECT_SPEC.md` / `docs/PROJECT_SPEC.zh-CN.md` are maintained in both languages. During active development, update the Chinese source (`*.zh-CN.md`) first and sync to the English counterpart before merging/releasing to prevent doc drift; formal course `Report` and `PPT` deliverables are maintained in English only.

### 5. Git Workflow
- **Language Policy**: Write **Git commit messages in English** following Conventional Commits (e.g., `feat(menu): add dish CRUD with MinIO upload`) without AI co-author trailers; write **GitHub Issues, Pull Requests, and code reviews in Chinese**.
- **Day-0 Contract Freeze**: Freeze `schema.sql`, `seed.sql`, route placeholders, and method signatures of `AuthService`, `OrderStateService`, `StorageService`, and `SseHub` on Day 0 before branching into parallel feature development.
