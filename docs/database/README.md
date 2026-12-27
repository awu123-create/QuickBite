# QuickBite MySQL Database

## 内容

- 根目录 `docker-compose.yml`：统一容器编排入口，`mysql` 服务直接使用官方
  `mysql:8.4` 镜像，并配置 `utf8mb4`、`utf8mb4_0900_ai_ci` 与 `+08:00` 时区。
- `backend/src/main/resources/db/migration`：唯一的 Flyway 迁移源文件：
  - `V1__create_tables.sql`：13 张业务表的字段与物理类型；
  - `V2__add_constraints.sql`：主键、`AUTO_INCREMENT`、外键、唯一约束与
    `CHECK` 约束；
  - `V3__create_indexes.sql`：按真实查询谓词建立的组合索引；
  - `V4__seed_data.sql`：英文演示数据与动态时间；
  - `V5__use_phone_as_user_identifier.sql`：电话号码设为必填唯一标识，邮箱改为可空且不再唯一。
  - `V6__add_location_coordinates.sql`：为 `store`、`customer_address` 增加 WGS84 经纬度，
    并用订单收货坐标快照回填既有 `orders`；不新增表。
- `docs/database/ldm.png`、`docs/database/pdm.png`：数据库逻辑模型与物理模型。

## 启动数据库

```bash
docker compose up -d mysql
docker compose ps
```

默认连接信息：

| 项目 | 默认值 |
|---|---|
| Host | `localhost` |
| Port | `3306` |
| Database | `quickbite` |
| Username | `quickbite` |
| Password | `quickbite` |

## 迁移方式

根目录 `docker-compose.yml` 只启动官方 MySQL 8.4 容器；业务 schema 由 Spring
Boot 的 Flyway 启动流程执行 `backend/src/main/resources/db/migration` 下的版本化迁移。
Compose 不会在 `/docker-entrypoint-initdb.d` 重复执行 SQL，避免后续接入后端时
出现“非空 schema 但没有 `flyway_schema_history`”的冲突。

如需在独立数据库上人工校验，可按版本顺序执行：

```bash
docker compose exec -T mysql \
  sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE"' \
  < backend/src/main/resources/db/migration/V1__create_tables.sql
```

其余 `V2-V6` 使用相同方式依次执行。

## V3 索引验证

在 MySQL 8.4.13 临时验证库中，使用 V4 种子并额外加入 5,000 条订单、500 条待抢配送样本，
对接口、订单工作台和经营看板对应的代表查询执行 `EXPLAIN ANALYZE` 后观察到：

| V3 索引 | 查询计划 |
|---|---|
| `idx_customer_address_user_default` | `customer_address` index lookup（`user_id`） |
| `idx_menu_category_store_parent_sort` | `menu_category` index lookup（`store_id`） |
| `idx_menu_item_category_available` | `menu_item` index lookup（`category_id, is_available`） |
| `idx_orders_user_created` | `orders` index lookup（`user_id`，720 行） |
| `idx_orders_store_status_updated` | `orders` covering index lookup（`store_id, status`，84 行） |
| `idx_orders_store_status_created` | `orders` covering index range scan（30 天窗口，119 行） |
| `idx_orders_store_user_status` | `orders` covering index lookup（客群集合，1,676 行） |
| `idx_order_item_order` | `order_item` index range scan（批量订单明细，6 行） |
| `idx_delivery_courier_active` | `delivery` index lookup（`courier_id, delivered_at IS NULL`） |
| `idx_delivery_pool_unclaimed` | `delivery` covering index lookup（`courier_id IS NULL`，501 行） |

`order_item.item_id` 不再重复创建 V3 索引，MySQL 为外键 `fk_order_item_item` 自动建立的索引已经覆盖
菜品销量聚合查询。验证用扩展数据只存在于临时库，不进入 V4 种子。

## 后续接入说明

Spring Boot 已使用 `mysql-connector-j` 与 `flyway-mysql`，默认 JDBC URL 指向根目录
Compose 中的 MySQL 8.4 服务，并通过 Hikari `connection-init-sql` 将会话时区固定为
`+08:00`。`Courier`、`Delivery`、`Review` 与 `ReviewImage` 运行时对象分别由
`com.quickbite.modules.{courier,delivery,review}.internal` 下的 `JdbcClient` 仓储映射到对应表。
