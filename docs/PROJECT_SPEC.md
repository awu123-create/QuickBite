# QuickBite Food Delivery Platform · Project Plan & Development Spec

**English** | [简体中文](./PROJECT_SPEC.zh-CN.md) · [Back to Repository Home](../README.md)

---

## 1. Core Workflow Diagram

![QuickBite Core Workflow and 4-Person Vertical Split](./assets/core-workflow.png)

---

## 2. Scope Boundaries & Closed Decisions (Scope & Non-goals)

### 1. Core Business Flows Across Four Roles
- **Customer**: Register & login, profile and delivery address book full CRUD (including physical deletion) → Home restaurant/dish search → Per-branch isolated cart ordering → Order confirmation page to verify items, address, and payment method and lock the order (`PENDING_PAYMENT`) → Dedicated cashier page to complete payment (`PAID`) or resume/cancel unpaid orders (`CANCELLED`) from order history → Live SSE timeline & SVG rider mini-map tracking → Post-delivery star rating, short text review, and multi-photo upload.
- **Merchant**: Manage branch menu category hierarchy and dishes (create, read, update, upload dish photos to MinIO, toggle availability `is_available`, and soft-delete `deleted_at`) → Receive newly paid orders via SSE, accept for preparation (`PREPARING`), and mark ready (`READY`, creating a dispatchable delivery task).
- **Courier**: Monitor ready-to-claim pool via SSE → Claim delivery via a single atomic conditional SQL update (`WAITING → ASSIGNED`) → Pick up at branch (`PICKED_UP`, advancing order to `DELIVERING`) → Confirm delivery (`DELIVERED`).
- **Analytics Lab**: Execute and inspect all 9 required complex SQL query categories live across the 15 relational tables (single-table, inner/outer/self joins, `GROUP BY + ORDER BY` aggregations, date/time functions, subqueries, correlated subqueries, `UNION / INTERSECT / EXCEPT` set operations, multi-table joins, and division queries).

### 2. Closed Business & Data Modeling Decisions
- **Branch-Scoped Cart**: `cart_item` is scoped to `(user_id, branch_id, item_id)`. Entering a branch displays, edits, and checks out only that branch's cart items without cross-branch mixing.
- **Two-Step Lock & Pay Transactions**: Submitting checkout (writing `orders[PENDING_PAYMENT]` + `order_item` + `payment[PENDING]` + clearing the branch cart) and confirming cashier payment (updating `payment[PAID]` + transitioning `orders[PAID]`) run as two distinct transactions modeling the real order/payment lifecycle.
- **Historical Snapshots & Physical vs. Soft Deletion**: `orders` snapshots the recipient name, phone, and full delivery address text at submission time, and `order_item` snapshots dish name and unit price. Consequently, `customer_address` supports true physical `DELETE` (satisfying the 10-pt full entity CRUD rubric without mutating historical orders), whereas `menu_item` uses availability toggling and soft deletion (`deleted_at`) to preserve historical order item references.
- **Review & Media Storage Seam**: No MongoDB or extra NoSQL store is introduced. Ratings and short review texts live directly in MySQL `review` for local ACID consistency and complex SQL joins; multi-photo attachments are normalized into `review_image` (`review 1:N review_image`, storing sort order and URL/key metadata) in strict 1NF compliance, while binary image payloads reside exclusively in stateless MinIO without local filesystem fallback.

### 3. Explicit v1 Non-goals
- **No Post-Payment Cancellation or Refund Arbitration**: Only unpaid (`PENDING_PAYMENT`) orders can be cancelled; post-payment mid-fulfilment cancellations, merchant rejections, and refunds are out of scope.
- **No Platform Super-Admin or Store Creation UI**: Restaurant brands, branches, staff bindings, and courier accounts are pre-seeded; the merchant web portal focuses strictly on category and dish management.
- **No Cross-Branch Split Checkout, Promotions, or Commercial SDKs**: No multi-branch merged checkout, coupons, tiered dynamic delivery fees, third-party payment gateways, or commercial GPS map SDKs (uses built-in simulated cashier payment and status/time-interpolated SVG route tracking).
- **No Heavy Boilerplate Architecture**: No tactical DDD ceremony or SQL-hiding ORMs (JPA / Hibernate).

---

## 3. Selected Tech Stack

| Layer | Choice | Purpose & Rationale |
|---|---|---|
| **Frontend** | Vue 3 + Vue Router 4 + Tailwind CSS 4 + Plain CSS/JS | SPA keeping custom CSS components and native validation; built-in `EN \| 中文` UI dictionary toggle (**default `EN`**) |
| **Backend** | Java 21 + Spring Boot 3.5 (Spring Web + `JdbcClient` + Flyway) | Explicit native SQL mapped to Java `record` types via `JdbcClient`; Flyway manages 3-part DDL & seed migrations |
| **Authentication** | `BCrypt` + Spring `HttpSession` (`HttpOnly; SameSite=Lax` Cookie) | Automatically carried by both `fetch` requests and native browser `EventSource` over same-origin proxy |
| **Events & Real-Time** | Spring `ApplicationEvent` + `SseEmitter` + Native `EventSource` | Transactions publish domain events; `@TransactionalEventListener(AFTER_COMMIT)` broadcasts SSE to all 3 roles |
| **Relational DB** | MySQL 8.4 LTS (Docker `mysql:8.4`, `InnoDB`, `utf8mb4`) | Stores 15 normalized business tables, short review texts, and media URL metadata; native `INTERSECT` / `EXCEPT` |
| **Object Storage** | MinIO (Docker `minio/minio` + `minio/mc` auto-bucket init) | Stateless S3-compatible object storage for merchant dish images and multi-photo customer reviews |
| **Modeling & Ops** | PowerDesigner / ERwin + Docker Compose | Forward-engineered LDM / PDM and 3-part MySQL DDL; one-command startup for `mysql:8.4` and `minio` |

---

## 4. Four-Person Team Split

| Member | End-to-End Business Flow | Exclusive Frontend Routes | Exclusive Backend Modules & Write-Owned Tables | Modeling & Course Deliverables |
|---|---|---|---|---|
| **Member 1**<br>Auth & Menu Admin | Registration, login & session auth → Profile & address book full CRUD (physical delete) → Merchant category & dish management (MinIO upload, availability & soft delete) | `/login`<br>`/profile`<br>`/merchant/menu` | **Modules**: `AuthController`, `AddressController`, `CatalogController`, `MerchantMenuController`, `AuthService`, `StorageService`<br>**Owned Tables (7)**: `app_user`, `customer_address`, `restaurant`, `branch`, `staff`, `menu_category`, `menu_item` | • User Management (10 pts) & Full Entity CRUD (10 pts)<br>• English Report Part 1 (Requirements Analysis & Use Cases, 10 pts) |
| **Member 2**<br>Ordering & Cashier | Home restaurant/dish search → Branch menu & sticky cart drawer → Checkout confirmation & order lock (`PENDING_PAYMENT`) → Cashier payment (`PAID`) → Order history (resume pay / cancel unpaid) | `/`<br>`/branches/:id`<br>`/checkout`<br>`/pay/:orderId`<br>`/orders` | **Modules**: `CartController`, `OrderController`, `PaymentController`, `OrderStateService`<br>**Owned Tables (4)**: `cart_item` (with `branch_id`), `orders`, `order_item`, `payment` | • Two-step order lock (address/item/price snapshots) & cashier payment transactions<br>• English Report Architecture & Transaction Design section |
| **Member 3**<br>SSE Fulfilment & Review | Merchant live order prep → Courier atomic claim & delivery → Customer SSE timeline & rider mini-map → Post-delivery multi-photo review (MinIO images) | `/merchant/orders`<br>`/courier`<br>`/orders/:id` | **Modules**: `MerchantOrderController`, `CourierController`, `ReviewController`, `SseNotificationListener`, `SseHub`<br>**Owned Tables (4)**: `courier`, `delivery`, `review`, `review_image` | • 3-role live fulfilment demo (10 pts) & atomic rider claim<br>• English Report UI/UX section + Presentation Slides (PPT, 10 pts) |
| **Member 4**<br>Forward Modeling & 9 SQL Labs | LDM → 3NF → PDM forward modeling → Flyway 3-part MySQL DDL & English seed scripts → 9-category complex SQL analytics lab | `/stats` | **Modules**: `StatsController`<br>**Table Access**: Read-only across all 15 tables (zero business table writes); sole steward of Flyway migrations, `schema.sql` & `seed.sql` | • LDM + 3NF + PDM (30 pts)<br>• 3-part DDL + 9 SQL query categories (30 pts)<br>• English Report Parts 2 & 3 + Final Report Integration |

*Note: The Group Leader verifies the complete package (English Report with signed cover sheet attachment, source code, and English PPT) and submits `TeamName_AssignmentName.zip` before the deadline.*

---

## 5. Development Conventions

### 1. Write Ownership & Event Decoupling
- **Single Route & Table Owner**: Each member edits only their assigned `View.vue` files and `Controller` classes, and executes `INSERT / UPDATE / DELETE` only on their write-owned tables; cross-domain reads use read-only `JOIN` queries.
- **Decoupled State Transitions & SSE Push**: Primary order status transitions (`PENDING_PAYMENT → PAID → PREPARING → READY → DELIVERING → DELIVERED` and `PENDING_PAYMENT → CANCELLED`) run exclusively through `OrderStateService`; direct external `UPDATE orders SET status = ...` statements are prohibited. `OrderStateService` and courier claim logic have **zero dependency** on `SseHub` — they publish in-memory domain events (e.g., `OrderLifecycleEvent`) via Spring `ApplicationEventPublisher`, while `SseNotificationListener` subscribes via `@TransactionalEventListener(phase = AFTER_COMMIT)` to broadcast SSE updates only after commit.
- **Relational vs. Stateless Object Storage Seam**: Dish photos and review images are uploaded to MinIO via `POST /api/files`. MySQL columns (`menu_item.image_url`, `review_image.image_url`) store object URL/key metadata only — never `BLOB` payloads or local server disk paths.

### 2. Forward Database Modeling, Flyway & Native SQL
- **Forward Modeling & Three-Part DDL**: Follow `Scope → LDM (10+ entities explicitly showing 1:1, 1:N, N:1, self-reference & logical M:N with cardinalities) → 3NF Normalization → PDM → MySQL DDL`. Flyway migrations split the schema per grading rules into `V1__create_tables.sql` (pure tables), `V2__add_constraints.sql` (`ALTER TABLE` for PK/FK/`UNIQUE`/`CHECK`, declaring `AUTO_INCREMENT` after adding primary keys), `V3__create_indexes.sql` (`CREATE INDEX`), and `V4__seed_data.sql`, alongside a consolidated `db/schema.sql` export for report verification.
- **Explicit Native SQL & Transactions**: All queries use readable native SQL via `JdbcClient`; courier order claiming must use a single conditional `UPDATE ... WHERE courier_id IS NULL AND status = 'WAITING'` checking `rowsAffected == 1`, and multi-table writes must be annotated with `@Transactional`.
- **English Seed Data**: Seed restaurants, branches, categories, dishes, and sample reviews are written in English with timestamps anchored to `NOW() - INTERVAL ...` and full-branch order coverage so the Division Query always returns non-empty results.

### 3. Unified REST Envelope & Real-Time SSE
- **Unified Response Envelope**: Every REST JSON endpoint returns `{ "code": 0, "message": "ok", "data": ... }`; validation and business conflicts are handled centrally by `@RestControllerAdvice` returning the appropriate HTTP status (`400/401/403/404/409/500`) with a non-zero error code envelope.
- **Snapshot + Post-Commit Stream**: Live views fetch an initial REST `GET` snapshot on mount and subscribe via native `new EventSource('/api/...')`, re-fetching the snapshot on reconnect.

### 4. Internationalization & Bilingual Documentation
- **UI Dictionary Toggle**: All static UI labels, buttons, table headers, status badges, and SQL category titles support `EN | 中文` switching with **`EN` as the default language**.
- **Single-Source Bilingual Docs**: Root `README.md` / `README.zh-CN.md` and `docs/PROJECT_SPEC.md` / `docs/PROJECT_SPEC.zh-CN.md` are maintained in both languages. During active development, update the Chinese source (`*.zh-CN.md`) first and sync to the English counterpart before merging/releasing to prevent doc drift; formal course `Report` and `PPT` deliverables are maintained in English only.

### 5. Git Workflow & Development Sequence
- **Development Sequence**: Proceed strictly in order: `1. Scope & Non-goals freeze → 2. Forward LDM/3NF/PDM modeling → 3. Flyway 3-part DDL & English seed scripts → 4. API/event contracts & Walking Skeleton merged to main → 5. Parallel vertical feature branches (feat/<module>) merged via PR`.
- **Language Policy**: Write **Git commit messages in English** following Conventional Commits (e.g., `feat(menu): add dish management with MinIO upload`, `fix(courier): guard atomic delivery claim`) without AI co-author trailers; write **GitHub Issues, Pull Requests, and code reviews in Chinese**.
