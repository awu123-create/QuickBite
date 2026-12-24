# QuickBite MySQL Database

## 内容

- `docker/database/Dockerfile`：基于 `mysql:8.4` 的数据库镜像，固定
  `utf8mb4`、`utf8mb4_0900_ai_ci` 与 `+08:00` 时区，并把建表脚本和迁移文件
  放入镜像。
- `backend/src/main/resources/db/migration`：Flyway 迁移源文件：
  - `V1__create_tables.sql`：13 张业务表的字段与物理类型；
  - `V2__add_constraints.sql`：主键、`AUTO_INCREMENT`、外键、唯一约束与
    `CHECK` 约束；
  - `V3__create_indexes.sql`：按真实查询谓词建立的组合索引；
  - `V4__seed_data.sql`：英文演示数据与动态时间。
- `db/schema.sql`：`V1-V3` 的合并导出，便于课程报告核对与人工检查。
- `db/seed.sql`：`V4` 的合并导出。

## 启动数据库

```bash
docker compose build mysql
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

数据库镜像负责提供 MySQL 8.4 运行环境；业务 schema 由 Spring Boot 的
Flyway 启动流程执行 `backend/src/main/resources/db/migration` 下的版本化迁移。
镜像不会在 `/docker-entrypoint-initdb.d` 重复执行 SQL，避免后续接入后端时
出现“非空 schema 但没有 `flyway_schema_history`”的冲突。

如需在独立数据库上人工校验，可按版本顺序执行：

```bash
docker compose exec -T mysql \
  sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE"' \
  < backend/src/main/resources/db/migration/V1__create_tables.sql
```

其余 `V2-V4` 使用相同方式依次执行。

## V3 索引验证

[db/verify_indexes.sql](../../db/verify_indexes.sql) 保存了与接口、订单工作台和经营看板对应的代表查询。
在 MySQL 8.4.13 临时验证库中，使用 V4 种子并额外加入 5,000 条订单、500 条待抢配送样本，
执行 `EXPLAIN ANALYZE` 后观察到：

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

当前分支只负责数据库镜像与 SQL。main 上现有 Spring Boot 脚手架仍使用
PostgreSQL 驱动；后续接入本数据库的分支需要把 JDBC URL、驱动和 Flyway 模块
切换为 MySQL（`mysql-connector-j`、`flyway-mysql`）。
