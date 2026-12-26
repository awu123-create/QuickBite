# QuickBite Food Delivery Platform · Project Plan & Development Spec

**English** | [简体中文](./PROJECT_SPEC.zh-CN.md) · [Back to Repository Home](../README.md)

---

## 1. Core Workflow Diagram

![QuickBite Core Workflow and 4-Person Split](./assets/core-workflow.png)

---

## 2. Scope Boundaries & Closed Decisions

### 1. Core Business Flows Across Four Surfaces
- **Customer**: Self-registration & login, profile and delivery address book full CRUD (with recipient name/phone and physical deletion) → Home store/dish search by city or keyword → Per-store isolated cart ordering → Order confirmation page to verify items, select address, add optional remark, and lock the order (`PENDING_PAYMENT`) → Dedicated cashier page to choose payment method and pay (`PAID`), or resume/cancel unpaid orders (`CANCELLED`) from order history → Live SSE timeline & SVG rider mini-map tracking → Post-delivery star rating, text review, and multi-photo upload.
- **Merchant**: Self-registration atomically creates the merchant's initial store and grants management access (signed-in merchants can also open and switch across multiple stores via `?storeId=`) → Manage store two-level menu category tree and dishes (create, read, update, upload dish photos to MinIO, toggle availability `is_available`, and physical deletion) → Receive newly paid store orders via SSE, accept for preparation (`PREPARING`), and mark ready (`READY`, atomically creating a dispatchable delivery row) → Inspect the Store Operational Analytics Dashboard (zero raw SQL exposed in Web UI; authentic business metrics execute all 9 required complex SQL query categories).
- **Courier**: Self-registration records initial vehicle type (`vehicle_type`); signed-in couriers can update vehicle type and toggle online availability (`is_available`: resting couriers cannot claim orders, and couriers with active undelivered tasks cannot clock off) → Monitor ready-to-claim pool via SSE → Claim delivery via a single atomic conditional SQL update (writing `courier_id` and `assigned_at`) → Pick up at store (writing `picked_up_at` and advancing order to `DELIVERING`) → Confirm delivery (writing `delivered_at` and advancing order to `DELIVERED`).
- **Merchant Operational Analytics**: Scoped to the authorized `storeId`, authentic business insight cards (dish revenue ranking, 30-day order volume & average delivery minutes, unsold dish & above-category-average price diagnostics, ordering vs. reviewing customer `UNION / INTERSECT / EXCEPT` cohorts, and loyal customers who ordered from every non-empty category of the store) cover all 9 required complex SQL categories.

### 2. Closed Business & Data Modeling Decisions
- **Single-Layer Physical Store & Multi-Store `M:N` Authorization**: Eliminates the empty two-tier `restaurant + branch` split in favor of a single `store` entity (each row represents an operating delivery storefront) paired with `merchant_store(user_id, store_id)` composite-PK `M:N` authorization. All three roles support self-registration: customers write `app_user`; couriers atomically write `app_user + courier`; merchants atomically write `app_user + store + merchant_store`. Every merchant REST and SSE endpoint passes explicit `/api/merchant/stores/{storeId}/...` path context — no mutable "current store" state is stored in `HttpSession`.
- **Store-Owned Menu Hierarchy & Redundancy-Free Cart**: `menu_category` attaches directly to `store_id` (with self-referencing `parent_id`), so every `menu_item` belongs uniquely to one store. Consequently, `cart_item` uses a `cart_item_id` surrogate primary key and stores `(user_id, item_id, quantity)` plus creation/update timestamps without a redundant `store_id` column (preventing dish/store mismatch bugs), while store views query and settle only items belonging to that store.
- **Two-Step Lock & Cashier Payment with Single Status Source of Truth**: Eliminates the pseudo-`1:1` `payment` shell table by embedding `payment_method` and `paid_at` directly in `orders` (14 columns total). Checkout lock (writing `orders[PENDING_PAYMENT]` + `order_item` + clearing the store's cart items) and cashier payment (conditionally updating `orders` to `PAID` with `payment_method` and `paid_at`) run as two distinct transactions. Similarly, `courier` shares `user_id` as its PK, and both `delivery` and `review` share `order_id` as their PK; `delivery` is created only when the merchant marks `READY` and drops a duplicate `delivery.status` column, representing progress solely via `courier_id`, `assigned_at / picked_up_at / delivered_at` timestamps, and `orders.status`.
- **Self-Contained Historical Snapshots & Zero Soft-Delete Tables**: `orders` snapshots recipient name, phone, and full delivery address text at lock time, and `order_item` snapshots dish name and unit price (omitting derived `line_total`), while `orders.address_id` and `order_item.item_id` are nullable with `ON DELETE SET NULL`. No table carries a `deleted_at` soft-delete column: temporary dish unavailability uses `is_available`, whereas deleting mistyped dishes and deleting customer addresses perform true physical `DELETE` (historical orders remain intact via snapshots; non-empty categories are guarded by `RESTRICT`).
- **Strict 3NF Reviews, Media Seam & Physical Type Rules**: `review` keys solely on `order_id` without duplicating derivable `user_id / store_id`; multi-photo attachments normalize into `review_image` (`review 1:N review_image`) in 1NF compliance with binary files stored exclusively in stateless MinIO. Monetary fields use `DECIMAL(10,2)`, timestamps use `DATETIME`, and fixed statuses/vehicle types use `VARCHAR(32) + CHECK (...)` constraints instead of MySQL `ENUM`.
- **Store-Scoped Analytics & Zero Raw SQL in Web UI**: No raw SQL text or rubric numbering appears in the Web UI. Set operations (`UNION / INTERSECT / EXCEPT` over store ordering vs. reviewing customers) and Division Queries (customers who ordered from every non-empty menu category of the current store) run strictly within a single store's boundary — preserving merchant privacy and ensuring newly registered empty stores never collapse existing stores' division query results to empty sets.

### 3. Explicit v1 Non-goals
- **No Post-Payment Cancellation, Multi-Attempt Payment Ledgers, or Refund Arbitration**: Only unpaid (`PENDING_PAYMENT`) orders can be cancelled; post-payment mid-fulfilment cancellations, merchant rejections, and refunds are out of scope.
- **No Platform Super-Admin Approval Backoffice**: Merchant self-registration activates the initial store immediately without manual platform license auditing, account banning, or commission settlement dashboards.
- **No Cross-Store Merged Checkout, Promotions, or Commercial SDKs**: No multi-store merged checkout, coupons, dynamic delivery fees, third-party payment gateways, or commercial GPS map SDKs (uses built-in simulated cashier checkout and status/time-interpolated SVG rider tracking).
- **No Heavy Boilerplate Architecture**: No tactical DDD ceremony or SQL-hiding ORMs (JPA / Hibernate).

---

## 3. Selected Tech Stack

| Layer | Choice | Purpose & Rationale |
|---|---|---|
| **Frontend** | Vue 3 + TypeScript + Vue Router 4 + Tailwind CSS 4 + Plain CSS | SPA keeping custom CSS components and native validation; built-in `EN \| 中文` UI dictionary toggle (**default `EN`**) |
| **Backend** | Java 21 + Spring Boot 3.5 (Spring Web + `JdbcClient` + Flyway) | Explicit native SQL mapped to Java `record` types via `JdbcClient`; Flyway manages 3-part DDL & seed migrations |
| **Authentication** | `BCrypt` + Spring `HttpSession` (`HttpOnly; SameSite=Lax` Cookie) | Automatically carried by both `fetch` requests and native browser `EventSource` over same-origin proxy |
| **Events & Real-Time** | Spring `ApplicationEvent` + `SseEmitter` + Native `EventSource` | Transactions publish domain events; `@TransactionalEventListener(AFTER_COMMIT)` pushes refresh signals to order/delivery views |
| **Relational DB** | MySQL 8.4 LTS (Docker `mysql:8.4`, `InnoDB`, `utf8mb4`) | Stores 13 3NF-normalized business tables, `VARCHAR(32) + CHECK` constraints, and media URL keys; native `INTERSECT` / `EXCEPT` |
| **Object Storage** | MinIO (Docker `minio/minio` + `minio/mc` auto-bucket init) | Stateless S3-compatible object storage for merchant dish images and multi-photo customer reviews |
| **Modeling & Ops** | Navicat Data Modeler + Docker Compose | Forward-engineered LDM / PDM diagrams and 3-part MySQL DDL; one-command startup for `mysql:8.4` and `minio` |

---

## 4. 13 Core Tables & Four-Person Team Split

### 1. 13 Normalized Business Tables Overview
- **Identity, Store & Menu Domain (6)**: `app_user`, `customer_address`, `store`, `merchant_store`, `menu_category`, `menu_item`
- **Cart & Order Checkout Domain (3)**: `cart_item`, `orders` (embeds delivery snapshots + `payment_method / paid_at`), `order_item` (embeds dish name & unit price snapshots)
- **Fulfilment & Multi-Photo Review Domain (4)**: `courier` (shared `user_id` PK), `delivery` (shared `order_id` PK), `review` (shared `order_id` PK), `review_image`

### 2. Four-Person Team Split (Single Route Owner + Transaction-Stage Ownership)

| Member | End-to-End Business Flow & Tx Stage | Exclusive Frontend Routes | Backend Modules & Primary Write Scope | Modeling & Course Deliverables |
|---|---|---|---|---|
| **Member 1**<br>Auth, Store & Menu Admin | 3-role registration (including merchant initial store creation & courier profile init) and session auth → Profile & address book full physical CRUD → Additional store creation, category tree & dish management (MinIO upload, availability & physical delete) | `/login`<br>`/profile`<br>`/merchant/menu` | **Modules**: `AuthController`, `AddressController`, `CatalogController`, `MerchantStoreController`, `MerchantMenuController`, `AuthService`, `StorageService`<br>**Primary Writes (6 + courier reg init)**: `app_user`, `customer_address`, `store`, `merchant_store`, `menu_category`, `menu_item` (initializes `courier` on rider signup) | • User Management (10 pts) & Full Entity CRUD (10 pts)<br>• English Report Part 1 (Requirements Analysis & Use Cases, 10 pts) |
| **Member 2**<br>Store Ordering & Cashier | Home store/dish search → Store menu & scoped cart drawer → Checkout confirmation & order lock (`PENDING_PAYMENT`) → Dedicated cashier payment (`PAID`) → Order history (resume pay / cancel unpaid `CANCELLED`) | `/`<br>`/stores/:id`<br>`/checkout`<br>`/pay/:orderId`<br>`/orders` | **Modules**: `CartController`, `OrderController`<br>**Primary Writes (3 · owns `orders` up to `PAID`)**: `cart_item`, `orders` (create, `PAID`, `CANCELLED`), `order_item` | • Two-step order lock (address/item/price snapshots) & cashier payment transactions<br>• English Report Architecture & Transaction Design section |
| **Member 3**<br>SSE Fulfilment & Review | Merchant live order prep & ready dispatch creation → Courier vehicle/availability controls & atomic claim/delivery → Customer SSE timeline & rider mini-map → Post-delivery multi-photo review (MinIO images) | `/merchant/orders`<br>`/courier`<br>`/orders/:id` | **Modules**: `MerchantOrderController`, `CourierController`, `OrderTrackingController`, `ReviewController`, `SseNotificationListener`, `SseHub`<br>**Primary Writes (4 + post-`PAID` `orders` status)**: `courier`, `delivery`, `review`, `review_image`, plus conditional post-`PAID` `orders.status` transitions within fulfilment transactions | • 3-role live fulfilment demo (10 pts) & atomic rider claim<br>• English Report UI/UX section + Presentation Slides (PPT, 10 pts) |
| **Member 4**<br>Forward Modeling & Store Analytics | Navicat LDM → 3NF → PDM forward modeling → Flyway 3-part MySQL DDL & English seed scripts → Merchant operational analytics dashboard (9 SQL categories without raw SQL in UI) | `/merchant/analytics` | **Modules**: `MerchantAnalyticsController`<br>**Table Access**: Read-only across all 13 tables (scoped by authorized `storeId`, zero business writes); sole steward of Flyway migrations (`V1-V4`) | • LDM + 3NF Relation Schemas + PDM (30 pts)<br>• 3-part DDL + 9 SQL query categories (30 pts)<br>• English Report Parts 2 & 3 + Final Report Integration |

*Note: The Group Leader verifies the complete package (English Report with signed cover sheet attachment, source code, and English PPT) and submits `TeamName_AssignmentName.zip` before the deadline.*

---

## 5. Development Conventions

### 1. Transaction-Stage Ownership, Explicit Store Auth & Event Decoupling
- **Single Route Owner & Transaction-Stage Table Writes**: Each member edits only their assigned `View.vue` files and `Controller` classes. Multi-table atomic operations (rider signup writing `app_user + courier`, marking ready updating `orders` and inserting `delivery`, pickup/delivery updating `delivery` and advancing `orders`) execute directly inside one local `@Transactional` method with strict precondition status checks — avoiding artificial cross-module callbacks. Member 2 owns `orders` transitions through `PAID` / `CANCELLED`; Member 3 owns post-`PAID` fulfilment transitions (`PREPARING → READY → DELIVERING → DELIVERED`).
- **Stateless Explicit Store Authorization**: Every merchant menu, order, analytics, and SSE endpoint carries `/api/merchant/stores/{storeId}/...` and invokes `AuthService.requireMerchantStore(userId, storeId)` against `merchant_store`, with write SQL also filtering `AND store_id = :storeId`.
- **Decoupled Transactions & Post-Commit SSE**: Order and delivery transaction services have **zero dependency** on `SseHub` — they publish domain events carrying `(orderId, storeId, status)` via `ApplicationEventPublisher`, while `SseNotificationListener` broadcasts refresh signals via `@TransactionalEventListener(phase = AFTER_COMMIT)`.
- **Relational vs. Stateless Object Storage Seam**: Dish photos and review images upload to MinIO via `POST /api/files`. MySQL columns (`menu_item.image_url`, `review_image.image_url`) store object URL/key metadata only — never `BLOB` payloads or local server disk paths.

### 2. Forward Database Modeling, Flyway & Query-Driven Indexing
- **Forward Modeling & Three-Part DDL**: Follow `Scope → Navicat LDM (13 entities explicitly showing 1:1, 1:N, N:1, self-reference & logical M:N with cardinalities) → 3NF Relation Schema Audit → MySQL 8.4 PDM → 3-Part DDL`. Flyway migrations split the schema per grading rules into:
  - `V1__create_tables.sql`: pure `CREATE TABLE` column and type definitions;
  - `V2__add_constraints.sql`: `ALTER TABLE` for primary keys (`AUTO_INCREMENT` declared after PK addition), foreign keys (`RESTRICT / CASCADE / SET NULL`), `UNIQUE`, and `VARCHAR(32)` status/numeric `CHECK` constraints;
  - `V3__create_indexes.sql`: secondary composite indexes derived strictly from actual `WHERE / JOIN / ORDER BY` predicates in the finalized API and analytics SQL queries and verified via `EXPLAIN ANALYZE` (never duplicating PK/`UNIQUE` leading indexes or adding speculative unused indexes);
  - `V4__seed_data.sql`: the single seed source containing English dynamic-time demonstration data.
- **Explicit Native SQL & Concurrency Guards**: All queries use readable native SQL via `JdbcClient`; store/dish search uses `EXISTS` semi-joins to prevent multi-table `LEFT JOIN + DISTINCT` row explosion; order lists paginate headers first and batch-fetch items via `WHERE order_id IN (...)`; courier claiming uses a single atomic `UPDATE delivery SET courier_id = :uid, assigned_at = NOW() WHERE order_id = :oid AND courier_id IS NULL` checking `rowsAffected == 1` (`409` on conflict).
- **English Dynamic-Time Seed Data**: Seed stores, categories, dishes, and sample reviews are written in English with timestamps anchored to `NOW() - INTERVAL ...`, pre-populating multi-store merchant ownership and full-category customer order coverage within seeded stores so single-store Division and Set queries always return non-empty results.

### 3. Unified REST Envelope & Real-Time SSE
- **Unified Response Envelope**: Every REST JSON endpoint returns `{ "code": 0, "message": "ok", "data": ... }`; validation and business conflicts are handled centrally by `@RestControllerAdvice` returning the appropriate HTTP status (`400/401/403/404/409/500`) with a non-zero error code envelope.
- **Snapshot + Post-Commit Stream**: SSE is scoped strictly to live order and delivery views (menus and analytics fetch on demand); live views fetch an initial REST `GET` snapshot on mount and subscribe via `new EventSource(...)`, closing the prior stream before re-fetching when switching `?storeId=`.

### 4. Internationalization & Bilingual Documentation
- **UI Dictionary Toggle**: All static UI labels, buttons, table headers, status badges, and analytics card titles support `EN | 中文` switching with **`EN` as the default language**; zero raw SQL text is displayed in the Web UI.
- **Single-Source Bilingual Docs**: Root `README.md` / `README.zh-CN.md` and `docs/PROJECT_SPEC.md` / `docs/PROJECT_SPEC.zh-CN.md` are maintained in both languages. Update the Chinese source (`*.zh-CN.md`) first and sync to the English counterpart before merging/releasing; formal course `Report` (containing SQL text and DB client execution screenshots) and `PPT` deliverables are maintained in English only.

### 5. Git Workflow & Development Sequence
- **Development Sequence**: Proceed strictly in order: `1. Scope & 13-table schema freeze → 2. Forward Navicat LDM/3NF/PDM modeling → 3. Flyway V1/V2 schema constraints & English seed scripts → 4. API/event contracts & Walking Skeleton merged to main → 5. Parallel vertical feature branches (feat/<module>), query-verified V3 indexes & PRs`.
- **Language Policy**: Write **Git commit messages in English** following Conventional Commits (e.g., `feat(store): support merchant self-registration with initial store`, `fix(courier): guard atomic delivery claim`) without AI co-author trailers; write **GitHub Issues, Pull Requests, and code reviews in Chinese**.

### 6. Code & Test Comment Conventions
- **Type & Field Comments**: Every domain enum, record, event, and public class must use Chinese Javadoc to state what the type represents and its domain concept or data table; describe record components and ordinary fields with `@param` or field comments.
- **Enum Constants**: Document each enum constant individually with its business meaning and lifecycle stage rather than describing only the enum type.
- **Constraints & Time Semantics**: Field comments must state allowed values or ranges, nullability and when nullable fields are `null`, and the time basis for timestamps; domain event timestamps are documented as UTC `Instant`.
- **Test File Header**: Every test file must place a block comment before `package` containing three sections: `Test Data` (fixed inputs, IDs, timestamps, enum values, and null cases), `Expected Result` (counts, field values, nullability, and event shape), and `Test Process` (brief steps from input setup to assertions, plus whether Spring context or a database is required).
- **Test Class & Method Comments**: Use Javadoc on the test class to summarize its goal and one sentence on each `@Test` method to state the contract under test; do not narrate code line by line.
- **Consistency & Boundaries**: Update comments whenever fields, enums, test data, or contracts change; never include credentials, personal or sensitive data, or AI attribution, and explain only intent, constraints, and non-obvious reasons.

### 7. Module Boundaries, OpenAPI Fragment Bundling & Engineering Gates (Closed Decisions)
- **Fine-Grained Domain Modules & `internal` Encapsulation**: The backend splits into a pure technical foundation `com.quickbite.platform.{api,session,persistence,sse,storage}` and 11 single-concept domain modules `com.quickbite.modules.{auth,address,store,menu,media,cart,order,courier,delivery,review,analytics}` (unimplemented modules are created on demand without empty placeholder packages). Each module root exposes only minimal cross-module contracts (`OrderStatus`, `OrderStatusChangedEvent`, `VehicleType`, `DeliveryPoolAction`, `DeliveryPoolChangedEvent`), while implementations reside inside `modules.<module>.internal`, mechanically enforced by ArchUnit (`ModuleArchitectureTest`) for acyclic dependencies, `internal` encapsulation, and exclusive SQL write ownership across all 13 tables. The frontend mirrors this layout under `frontend/src/{app,shell,pages,features,shared}`, forbidding lateral imports across `features/*` via `oxlint` `no-restricted-imports` and composing features exclusively inside `pages/`.
- **Concept-Scoped OpenAPI Fragments, Single Bundled Artifact & Orval Client Generation**: API contracts live at the repository root under `api/openapi/`. `api/openapi/spec/document.yaml` owns top-level metadata and `cookieAuth`; `api/openapi/spec/shared.yaml` owns the single canonical copy of `SuccessMeta`, `ErrorResponse`, shared error responses, path parameters, and cross-module enums; domain fragments are maintained per concept under `<module>.yaml` (currently `courier.yaml`, `delivery.yaml`, and `review.yaml`, with remaining modules added as finalized without empty placeholders), bundled deterministically by `scripts/bundle-openapi.sh` into `api/openapi/openapi.yaml`, and consumed by Orval (`frontend/orval.config.ts`) to auto-generate typed `fetch` endpoints, TypeScript models, and Zod request schemas under `frontend/src/shared/api/generated/` (`make openapi-check` enforces zero drift across both the bundled spec and generated client; never hand-edit generated files).
- **Unified Build Entrypoint & Layered Gates**: The root `Makefile` provides unified targets (`make setup-hooks`, `make check`, `make backend-it`). Local `pre-commit` hooks run fast incremental checks on staged files plus `commit-msg` English Conventional Commits validation; GitHub Actions CI runs a fast container-free `verify` job (Gitleaks, merged Flyway migration immutability, OpenAPI bundle drift + Redocly lint, backend Spotless/Checkstyle/Error Prone/ArchUnit/unit tests, frontend `oxfmt`/`oxlint`/`vue-tsc`/`vite build`) alongside a real MySQL 8.4 `integration-test` job (`QUICKBITE_IT=true`).
