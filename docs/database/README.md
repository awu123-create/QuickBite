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
  - `V5__use_phone_as_user_identifier.sql`：电话号码设为必填唯一标识，邮箱改为可空且不再唯一；
  - `V6__add_analytics_paid_at_index.sql`：按 `paid_at` 统计近 30 天付款趋势的 `(store_id, status, paid_at, total_amount)` 覆盖索引（版本号 V6 为预留编号，新库由 Flyway 按版本升序先于 V7 应用）；
  - `V7__add_user_role.sql`：新增 `user_role(user_id, role)`（复合主键、`user_id` 外键与角色
    `CHECK`），回填原 `app_user.role` 后删除旧列与 `ck_app_user_role`。V1 基线 13 张表加 V7 后共
    14 张业务表；
- `docs/database/analytics/course-queries.sql`：经营看板九类课程 SQL 的纯 SQL 脚本（14 条查询，按 `@storeId` 单店参数运行），用于 MySQL 客户端验证与报告截图。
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

其余迁移文件按版本号顺序依次执行。若手工建库，请注意只执行 SQL 文件不会写入
`flyway_schema_history`，正式环境仍应由后端启动时的 Flyway 执行。

## 角色归属与登录会话（V7）

- `user_role(user_id, role)` 是账号角色关系的唯一数据源：`app_user` 与 `user_role` 为
  `1 : N` 关系，一个账号可拥有多个角色（如 `CUSTOMER` 与 `COURIER`），同一 `(user_id, role)`
  由复合主键保证唯一。
- `app_user.phone` 仍为全局唯一登录手机号；注册时新手机号写入首个 `user_role`，已有手机号在密码
  匹配时向同一 `user_id` 补绑新角色并初始化对应角色档案/门店。
- 登录请求显式携带目标角色 `role`，服务端校验 `(user_id, role)` 存在于 `user_role` 后，将
  `HttpSession` 绑定到 `SessionUser(userId, role)`；`AuthUser.role` 表示当前会话激活的角色。
- 同步建模图时在 Navicat 源模型中删除 `app_user.role`，新增 `user_role` 实体（`user_id`、`role`
  联合主键，`user_id` 外键指向 `app_user`），再导出 `docs/database/ldm.png` 与 `pdm.png`。

## 经营看板九类 SQL 脚本（容器执行）

后端运行版 SQL 位于 `modules/analytics/internal/MerchantAnalyticsRepository.java`（`JdbcClient` 参数 `:storeId`），纯 SQL 脚本使用同一逻辑和 MySQL 用户变量 `@storeId`。在已启动并迁移完成的 MySQL 容器中运行：

```bash
# 默认门店 1（也可通过 --init-command="SET @storeId=2" 指定门店 2 或 3）
docker exec -i quickbite-mysql \
  sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --table "$MYSQL_DATABASE"' \
  < docs/database/analytics/course-queries.sql
```

脚本共 14 条查询（第 2 类 3 条、第 4 类 2 条、第 7 类 3 条，其余各 1 条），不写入任何业务表，也不会被 Flyway 或 Spring 自动执行。门店 1 的 14 条查询在 V4 种子下均有非空结果。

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
