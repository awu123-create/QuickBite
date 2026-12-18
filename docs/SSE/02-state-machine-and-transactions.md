# 状态机与并发事务设计

[返回目录](./README.md)

本文定义订单与配送的数据时机、骑手听单规则，以及成员 3 负责的本地事务和并发控制。模块职责与事件结构见 [模块架构与领域事件](./01-architecture-and-events.md)。

## 一、订单状态流转

| 当前状态 | 目标状态 | 操作者 | 触发动作 | 事务内关键写入 |
|---|---|---|---|---|
| `PENDING_PAYMENT` | `PAID` | 顾客 | 收银台付款 | 由成员 2 负责；提交后发布 `OrderStatusChangedEvent` |
| `PENDING_PAYMENT` | `CANCELLED` | 顾客 | 取消未付订单 | 由成员 2 负责；提交后发布 `OrderStatusChangedEvent` |
| `PAID` | `PREPARING` | 商家 | 接单备餐 | 条件更新 `orders.status`、`orders.updated_at` |
| `PREPARING` | `READY` | 商家 | 标记出餐 | 条件更新 `orders.status`、`orders.updated_at`，同事务插入 `delivery` |
| `READY` | `DELIVERING` | 骑手 | 到店取餐 | 写入 `delivery.picked_up_at`、`delivery.updated_at`，同事务推进订单状态 |
| `DELIVERING` | `DELIVERED` | 骑手 | 确认送达 | 写入 `delivery.delivered_at`、`delivery.updated_at`，同事务推进订单状态 |

除上表外不允许跳转或回退。非法状态、重复点击、并发冲突统一返回 `409`，前端收到后重新拉取快照。

状态边界：

- `PENDING_PAYMENT`、`PAID`、`CANCELLED` 由成员 2 写入。
- 成员 2 在付款或取消事务提交后发布 `OrderStatusChangedEvent`。
- `PREPARING`、`READY`、`DELIVERING`、`DELIVERED` 由成员 3 写入并发布事件。
- 成员 2 的业务服务不得直接调用 `SseHub`。

## 二、配送单数据时机

`delivery` 仅在订单进入 `READY` 时创建，`order_id` 同时作为主键保证一单一配送：

| 阶段 | 数据特征 | 含义 |
|---|---|---|
| 未创建 | `delivery` 无记录 | 订单尚未出餐 |
| 待抢 | `courier_id IS NULL`，`assigned_at IS NULL` | 已出餐，可被任意听单中的骑手抢单 |
| 已分配 | `courier_id` 与 `assigned_at` 非空，`picked_up_at IS NULL` | 已由某骑手接单，尚未取餐 |
| 配送中 | `picked_up_at` 非空，`delivered_at IS NULL` | 骑手已取餐，订单应为 `DELIVERING` |
| 已送达 | `delivered_at` 非空 | 配送完成，订单应为 `DELIVERED` |

`delivery` 不增加独立 `status` 列，履约阶段由 `orders.status` 与上述时间戳共同表达。

## 三、骑手听单状态规则

- `courier.is_available = TRUE` 表示听单中，`FALSE` 表示休息中。
- 抢单前必须校验骑手存在且正在听单。
- 休息中的骑手调用抢单接口返回 `409`。
- 骑手存在 `courier_id = :uid AND delivered_at IS NULL` 的在途配送时，切换休息返回 `409`。
- **抢单与收工并发保护**：两个事务都先对当前骑手行执行 `SELECT ... FOR UPDATE`，再分别执行抢单或收工校验。这样“抢单成功”和“切换休息”在同一骑手维度串行化，不会出现刚收工又成功抢到新单的竞态。跨骑手抢同一订单仍由 `delivery` 的条件更新决定唯一赢家。
- 一个骑手允许同时持有多个配送任务，因此行锁只串行化同一骑手的听单状态与抢单动作，不把“已有在途单”当作禁止继续抢单的条件。

## 四、事务与并发实现

以下 SQL 按当前 LDM/PDM 的物理列名编写；状态合法值及数据库约束以 `V2` 为准。所有写操作都在 `@Transactional` 中执行，受影响行数不等于 `1` 时抛出业务异常并回滚。MySQL 容器与会话时区必须统一为 `Asia/Shanghai`，确保 SQL 中的 `NOW()` 与 Java 的 `DATETIME`/`Instant` 转换一致。

### 1. 商家接单

```sql
UPDATE orders
   SET status = 'PREPARING',
       updated_at = NOW()
 WHERE order_id = :orderId
   AND store_id = :storeId
   AND status = 'PAID';
```

受影响行数必须为 `1`。事务内发布 `OrderStatusChangedEvent(PREPARING)`。

### 2. 商家标记出餐

```sql
UPDATE orders
   SET status = 'READY',
       updated_at = NOW()
 WHERE order_id = :orderId
   AND store_id = :storeId
   AND status = 'PREPARING';

INSERT INTO delivery (order_id, created_at, updated_at)
VALUES (:orderId, NOW(), NOW());
```

两步处于同一事务。订单条件更新负责并发去重：重复的 `ready` 请求只有一个能更新成功，第二个得到 `0` 行并返回 `409`，不会重复创建 `delivery`。`delivery.order_id` 主键继续提供数据库层兜底；`courier_id` 与三个配送时间戳保持 `NULL`，等待骑手抢单。

事务内发布：

- `OrderStatusChangedEvent(READY)`
- `DeliveryPoolChangedEvent(CREATED)`

### 3. 骑手切换听单状态

1. 执行 `SELECT user_id, is_available FROM courier WHERE user_id = :uid FOR UPDATE`。
2. 若切换为休息，检查不存在 `delivery.courier_id = :uid AND delivered_at IS NULL`。
3. 使用同一条 `UPDATE courier` 更新可选的 `vehicle_type` 与 `is_available`，同时设置 `updated_at = NOW()`，不得修改 `created_at`。`vehicle_type` 仅允许 `BICYCLE`、`EBIKE`、`MOTORCYCLE`，服务层与 `V2` 的 `CHECK` 约束保持一致。
4. 提交事务；该动作不发布 SSE。

修改车型可以与听单状态在同一次 `PATCH` 中提交，但必须共用一个事务。任一校验失败都不得留下半更新状态。

### 4. 骑手原子抢单

1. 执行 `SELECT user_id, is_available FROM courier WHERE user_id = :uid FOR UPDATE`。
2. 校验骑手正在听单，否则返回 `409`。
3. 执行单条原子条件更新：

```sql
UPDATE delivery
   SET courier_id = :uid,
       assigned_at = NOW(),
       updated_at = NOW()
 WHERE order_id = :orderId
   AND courier_id IS NULL;
```

4. 受影响行数为 `1` 才成功；为 `0` 时，在不泄露其他骑手信息的前提下区分 `404` 与 `409`。
5. 事务内发布 `DeliveryPoolChangedEvent(CLAIMED)`。

不同骑手抢同一订单时，由 `delivery` 条件更新选出唯一赢家。骑手行锁只串行化同一骑手的状态切换与抢单，不让不同骑手之间互相阻塞。

### 5. 骑手到店取餐

```sql
UPDATE delivery
   SET picked_up_at = NOW(),
       updated_at = NOW()
 WHERE order_id = :orderId
   AND courier_id = :uid
   AND assigned_at IS NOT NULL
   AND picked_up_at IS NULL
   AND EXISTS (
       SELECT 1 FROM orders
        WHERE order_id = :orderId AND status = 'READY'
   );

UPDATE orders
   SET status = 'DELIVERING',
       updated_at = NOW()
 WHERE order_id = :orderId
   AND status = 'READY';
```

两条更新受影响行数都必须为 `1`，否则整个事务回滚并返回 `409`。提交后发布 `OrderStatusChangedEvent(DELIVERING)`。

### 6. 骑手确认送达

```sql
UPDATE delivery
   SET delivered_at = NOW(),
       updated_at = NOW()
 WHERE order_id = :orderId
   AND courier_id = :uid
   AND picked_up_at IS NOT NULL
   AND delivered_at IS NULL
   AND EXISTS (
       SELECT 1 FROM orders
        WHERE order_id = :orderId AND status = 'DELIVERING'
   );

UPDATE orders
   SET status = 'DELIVERED',
       updated_at = NOW()
 WHERE order_id = :orderId
   AND status = 'DELIVERING';
```

两条更新受影响行数都必须为 `1`，否则回滚并返回 `409`。提交后发布 `OrderStatusChangedEvent(DELIVERED)`。

### 7. 评价与晒图

服务端在同一事务中完成：

1. 校验订单存在、`orders.user_id == 当前用户`、`orders.status == 'DELIVERED'`。
2. 校验 `imageUrls` 数量为 `0` 至 `6`，允许为空数组；每个路径非空、最长 255 字符且属于允许的 MinIO 桶和对象前缀，禁止写入任意外部地址。具体归属校验复用成员 1 的 `StorageService` 能力。
3. 向 `review(order_id, rating, comment, created_at)` 插入一行；`order_id` 主键冲突映射为 `409`。
4. 按数组顺序向 `review_image(order_id, image_url, sort_order, created_at)` 批量插入图片路径元数据；`image_id` 由数据库生成，客户端不得传入。
5. 提交事务并返回评价快照。

```sql
INSERT INTO review (order_id, rating, comment, created_at)
VALUES (:orderId, :rating, :comment, NOW());

INSERT INTO review_image (order_id, image_url, sort_order, created_at)
VALUES (:orderId, :imageUrl, :sortOrder, NOW());
```

`review_image.order_id` 关联 `review.order_id`，因此必须先插入 `review` 再批量插入图片。`comment` 可空且最长 500 字符，`image_url` 非空且最长 255 字符；`rating` 写入 `INT` 列并由接口校验为 1 至 5。

MinIO 上传与数据库事务无法组成单一 ACID 事务。图片由前端先通过成员 1 的 `POST /api/files` 上传，再提交评价元数据。上传接口负责拒绝超过 `5 MB` 的文件，并且只接受文件签名匹配 `image/jpeg`、`image/png`、`image/webp` 的图片；评价接口负责校验 `0` 至 `6` 张的数量上限与对象路径归属。

- 若图片已上传而数据库提交失败，数据库不会出现悬空引用。
- 未引用对象不做跨系统事务补偿，由后续可选清理任务处理，本项目不为此增加复杂框架。
- MySQL 只保存 `review_image` 路径元数据，不保存二进制，也不写本地磁盘。
