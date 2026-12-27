# 模块架构与领域事件

[返回目录](./README.md)

本文定义成员 3 的职责边界、不可破坏的业务约束、后端模块依赖和领域事件契约。状态流转与事务 SQL 见 [状态机与并发事务设计](./02-state-machine-and-transactions.md)；对外接口与 SSE 协议见 [API 与 SSE 契约](./03-api-and-sse-contract.md)。

## 一、模块范围

### 1. 负责内容

- **商家端 `/merchant/orders`**：按授权 `storeId` 查看已付款订单，接单备餐并标记出餐。
- **骑手端 `/courier`**：修改车型、切换听单状态、实时监听待抢配送池、原子抢单、取餐和确认送达。
- **顾客端 `/orders/:id`**：实时查看订单状态、骑手配送进度和真实地图组件展示的取送位置，送达后提交星级文字评价与多张晒图。
- **后端模块**：`MerchantOrderController`、`CourierController`、`OrderTrackingController`、`ReviewController`、`SseNotificationListener`、`SseHub`。其中 `OrderTrackingController` 为新增模块，由成员 3 独立维护。
- **主责写入**：`courier`、`delivery`、`review`、`review_image`，并在 `PAID` 之后的履约事务内条件推进 `orders.status` 与 `orders.updated_at`。
- **只读依赖**：`orders`、`order_item`、`store`、`menu_item`、`app_user`、`merchant_store` 等；读取不得越权，且商家接口必须校验 `merchant_store`。

### 2. 明确不做

- 不处理未支付锁单、收银台付款和未支付订单取消；`PAID` 及之前的状态由成员 2 负责。
- 不新增 `delivery.status` 第二套状态枚举，履约进度统一由 `orders.status` 与 `delivery` 时间戳表达。
- 后端不接入地图 SDK 或实时 GPS 服务；后端直接返回门店与订单收货快照的 WGS84 坐标，前端用 Leaflet 栅格地图展示路线与骑手进度估算，不再调用外部地理编码。
- 不在 MySQL 中保存图片二进制，也不写入应用服务器本地磁盘；图片统一经 MinIO 保存路径元信息。
- 不实现跨实例事件总线。当前部署为单 Spring Boot 实例，`SseHub` 使用进程内连接表；多实例部署与 Redis Pub/Sub 不在本项目范围内。
- 不在 Web 页面展示裸 SQL 或课程题型编号。

## 二、与 LDM/PDM 的字段对齐

当前 LDM/PDM 已经确定以下表、主键和字段，本模块的 SQL、接口映射与测试均按此执行：

| 表 | 本模块使用的关键字段 | 对齐说明 |
|---|---|---|
| `orders` | `order_id` 主键，`user_id`、`store_id`、`status VARCHAR(32)`、`contact_name`、`contact_phone`、`delivery_address`、`remark`、`total_amount`、`payment_method`、`paid_at`、`created_at`、`updated_at` | 成员 3 只条件推进 `PAID` 之后的 `status`，并同步刷新 `updated_at` |
| `courier` | `user_id` 主键/外键、`vehicle_type VARCHAR(32)`、`is_available TINYINT(1)`、`created_at`、`updated_at` | `vehicle_type` 只允许 `BICYCLE`、`EBIKE`、`MOTORCYCLE`；修改车型或听单状态时同步刷新 `updated_at` |
| `delivery` | `order_id` 主键/外键、`courier_id`、`assigned_at`、`picked_up_at`、`delivered_at`、`created_at`、`updated_at` | 无独立状态列；出餐插入时写入 `created_at`、`updated_at`，后续每次更新刷新 `updated_at` |
| `review` | `order_id` 主键/外键、`rating INT`、`comment VARCHAR(500)`、`created_at` | 一单一条、只插入不更新；`comment` 可空，接口字段名统一为 `comment` |
| `review_image` | `image_id` 主键、`order_id` 外键、`image_url VARCHAR(255)`、`sort_order INT`、`created_at` | `image_id` 由数据库生成；`image_url` 保存 MinIO 对象路径，`sort_order` 按前端提交的数组顺序写入 |

字段使用约束：

- 订单主键是 `orders.order_id`，所有订单相关条件更新、子查询和查询参数都使用 `order_id`，不得写成泛化的 `id`。
- `orders.updated_at`、`delivery.updated_at`、`courier.updated_at` 均为非空列；每次更新对应表时必须同时设置 `updated_at = NOW()`，`created_at` 只在首次插入时写入。
- `delivery`、`review`、`review_image` 的主键与外键关系以 PDM 为准：`delivery.order_id` 指向 `orders.order_id`，`delivery.courier_id` 指向 `courier.user_id`，`review.order_id` 与 `review_image.order_id` 建立一评多图关系。
- `review.comment` 最长 500 字符，`review_image.image_url` 最长 255 字符；请求中的 `imageUrls` 顺序决定 `sort_order`。
- `courier.vehicle_type` 的数据库 `CHECK`、接口校验、前端选项与英文种子数据统一使用 `BICYCLE`、`EBIKE`、`MOTORCYCLE` 三个大写英文值。

## 三、不可破坏的业务约束

1. **单一订单状态机**：`orders.status` 是履约进度的唯一事实来源，所有状态更新必须带前置状态条件并校验受影响行数，同时刷新 `orders.updated_at`。
2. **阶段写权限清晰**：成员 2 只推进到 `PAID`；`PAID` 之后由成员 3 推进到 `PREPARING`、`READY`、`DELIVERING`、`DELIVERED`。
3. **出餐即建配送单**：商家标记 `READY` 时，必须在同一本地事务内创建唯一一条 `delivery` 记录，并写入 `created_at`、`updated_at`。
4. **抢单原子性**：同一配送单只能被一名骑手抢到；条件更新必须包含 `courier_id IS NULL`，只有受影响行数为 `1` 才算成功，否则返回 `409`。
5. **听单状态一致性**：休息中的骑手不能抢单；仍有未送达在途单时不能切换为休息状态。
6. **事务与 SSE 解耦**：业务服务只发布领域事件，不依赖 `SseHub`；监听器通过 `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` 在事务成功提交后广播。事务回滚时不得产生 SSE 推送。
7. **快照优先、事件为刷新信号**：实时页面先拉 REST 快照，再建立 SSE。SSE 数据保持最小化，前端把事件作为刷新或增量更新信号，不能把 SSE 当作权限和最终数据来源。
8. **显式门店鉴权**：所有商家端 REST 与 SSE 接口都通过 `/api/merchant/stores/{storeId}/...` 携带门店，并调用 `AuthService.requireMerchantStore(userId, storeId)`；写 SQL 同时附带 `AND store_id = :storeId`。
9. **顾客与骑手隔离**：顾客只能订阅自己的订单流；骑手待抢池流只包含抢单所需的最小字段，不广播顾客电话、地址或备注。
10. **评价唯一且归属明确**：仅订单所有者可在订单送达后评价一次；`review.order_id` 是主键，`review_image.order_id` 关联同一评价，重复提交返回 `409`。
11. **无冗余状态列**：履约阶段由 `orders.status`、`courier_id`、`assigned_at`、`picked_up_at`、`delivered_at` 推导，不增加重复的状态列。

## 四、组件与依赖方向

### 1. 组件职责

| 组件 | 职责 |
|---|---|
| `MerchantOrderController` | 商家订单快照、接单、出餐、商家门店 SSE 入口 |
| `CourierController` | 骑手资料与听单状态、配送池快照、抢单、取餐、送达、骑手 SSE 入口 |
| `ReviewController` | 顾客评价提交与 `review_image` 元数据写入 |
| `OrderTrackingController`（新增，成员 3 维护） | 顾客订单配送快照、取送地址位置与订单 SSE 入口，避免把顾客能力塞进商家或骑手控制器 |
| `MerchantOrderService`、`CourierService`、`ReviewService`（建议） | 执行本地事务、条件更新、受影响行数校验，并发布领域事件 |
| 领域事件 record | `OrderStatusChangedEvent`、`DeliveryPoolChangedEvent`，作为成员 2 与成员 3 的共享事件契约 |
| `SseNotificationListener` | 在事务提交后消费领域事件，把最小刷新信号路由到目标频道 |
| `SseHub` | 维护 `SseEmitter` 连接表、心跳、广播、异常清理；不查询数据库 |
| 前端 SSE 封装 | 管理连接生命周期、门店切换、断线重连、快照补偿与竞态丢弃 |

### 2. 依赖方向

```text
Controller / Transactional Service
        |
        +--> MySQL 8.4
        |
        +--> ApplicationEventPublisher
                    |
                    v
             [事务提交后]
        SseNotificationListener --> SseHub --> EventSource

成员 2 OrderService
    --publish OrderStatusChangedEvent(PAID / CANCELLED)-->
    SseNotificationListener
```

硬性约束：

- 业务服务不得注入 `SseHub`，不得直接向浏览器发送 SSE。
- `SseHub` 不得访问数据库或调用鉴权服务；鉴权在 Controller 建立连接时完成。
- 领域事件在业务事务内、全部数据库写入成功之后发布；监听器在事务提交后执行。
- `SseNotificationListener` 必须捕获广播异常，单个坏连接不能影响事务结果或其他订阅者。

## 五、领域事件契约

### 1. 事件结构

领域事件契约分别位于订单与配送模块根包（`com.quickbite.modules.order` 与 `com.quickbite.modules.delivery`），字段命名固定如下：

```java
package com.quickbite.modules.order;

public record OrderStatusChangedEvent(
        long orderId,
        long storeId,
        String status,
        Instant occurredAt
) {}
```

```java
package com.quickbite.modules.delivery;

public record DeliveryPoolChangedEvent(
        long orderId,
        long storeId,
        String action,      // CREATED | CLAIMED
        Instant occurredAt
) {}
```

`occurredAt` 使用 `Instant` 并输出 UTC ISO-8601（`Z` 后缀），前端按浏览器时区展示。应用统一时区固定为 `Asia/Shanghai`：MySQL 容器与会话时区、JDBC 时间转换和 Java 时区配置必须保持一致；MySQL `DATETIME` 按 `Asia/Shanghai` 写入和解释后再转换为 `Instant`，禁止依赖不同进程的默认时区。

### 2. 发布责任

| 事件 | 发布方 | 时机 |
|---|---|---|
| `OrderStatusChangedEvent(status=PAID)` | 成员 2 的付款事务 | `orders` 成功更新为 `PAID` 后、事务返回前 |
| `OrderStatusChangedEvent(status=CANCELLED)` | 成员 2 的取消事务 | 未支付订单成功取消后 |
| `OrderStatusChangedEvent` | 成员 3 的履约服务 | `PREPARING`、`READY`、`DELIVERING`、`DELIVERED` 更新成功后 |
| `DeliveryPoolChangedEvent(action=CREATED)` | 成员 3 的出餐事务 | `delivery` 插入成功后 |
| `DeliveryPoolChangedEvent(action=CLAIMED)` | 成员 3 的抢单事务 | `courier_id` 原子写入成功后 |

事件路由规则由 `SseNotificationListener` 统一负责：

- `OrderStatusChangedEvent` 始终通知对应顾客订单频道。
- 状态为 `PAID`、`PREPARING`、`READY`、`DELIVERING`、`DELIVERED` 时，同时通知对应门店频道。
- `CANCELLED` 只发生在付款前，不向商家门店频道广播。
- `DeliveryPoolChangedEvent` 广播到所有在线骑手的待抢池频道。
