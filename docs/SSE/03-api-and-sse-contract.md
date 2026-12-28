# API 与 SSE 契约

[返回目录](./README.md)

本文给出成员 3 已冻结的 REST 接口、错误约定、SSE 频道和事件格式。机器可读契约见 [openapi.yaml](../../api/openapi/openapi.yaml)（概念源分片位于 `api/openapi/spec/{courier,delivery,merchant-store,merchant-menu,review}.yaml`）。未列明的内部实现细节可以调整，但不得改变接口路径、字段、枚举和上传限制；领域事件 record 见 [模块架构与领域事件](./01-architecture-and-events.md)。

## 一、通用约定

所有普通 REST 接口继续使用统一信封：

```json
{
  "code": 0,
  "message": "ok",
  "data": {}
}
```

SSE 接口直接返回 `text/event-stream`，不套 JSON 信封。普通 JSON 错误响应沿用全局非 `0` 错误码。

本模块全部 SSE 接口统一以 `/event` 作为路径后缀。

### 错误状态约定

| HTTP 状态 | 使用场景 |
|---|---|
| `400` | 参数格式、评分范围、无效车型、图片数量/类型/大小或元数据不符合规则 |
| `401` | 未登录或会话失效 |
| `403` | 无门店授权、非骑手、非订单所有者 |
| `404` | 目标订单或配送单不存在 |
| `409` | 非法状态转换、抢单失败、已有在途单时收工、重复评价 |
| `500` | 未预期服务端错误 |

所有写操作响应都携带最新可见快照。前端提交期间禁用重复按钮；若网络超时导致结果未知，应重新拉快照确认，而不是直接重复提交状态变更。

## 二、商家端接口

| 方法与路径 | 说明 | 成功状态 | 关键冲突 |
|---|---|---|---|
| `GET /api/merchant/stores` | 当前商家账号拥有的全部门店，按首店创建顺序排列 | `200` | 非商家 `403` |
| `POST /api/merchant/stores` | 为当前商家账号新增门店并写入门店授权 | `201` | 缺少必填资料 `400` |
| `GET /api/merchant/stores/{storeId}/orders?status=...` | 当前门店订单快照，可按状态筛选 | `200` | 无门店权限 `403` |
| `POST /api/merchant/stores/{storeId}/orders/{orderId}/accept` | 接单备餐：`PAID → PREPARING` | `200` | 非法状态 `409` |
| `POST /api/merchant/stores/{storeId}/orders/{orderId}/ready` | 标记出餐：`PREPARING → READY` 并创建 `delivery` | `200` | 非法状态 `409` |
| `GET /api/merchant/stores/{storeId}/orders/event` | 商家订单 SSE 流 | `200 text/event-stream` | 无门店权限 `403` |

商家注册在同一事务内创建账号、首店与 `merchant_store` 授权；后续连锁门店通过
`POST /api/merchant/stores` 新增。门店列表接口只返回当前账号的授权门店。
`accept` 与 `ready` 不需要请求体。响应返回更新后的订单摘要，便于前端立即校正界面。

所有带 `{storeId}` 的商家订单 REST 与 SSE 接口必须先校验商家角色，再调用
`AuthService.requireMerchantStore(userId, storeId)`；SQL 同时附带 `AND store_id = :storeId`。

## 三、骑手端接口

| 方法与路径 | 说明 | 成功状态 | 关键冲突 |
|---|---|---|---|
| `GET /api/couriers/me` | 当前车型、听单状态、在途单数量 | `200` | 非骑手 `403` |
| `PATCH /api/couriers/me` | 修改车型或切换听单状态，字段为可选部分更新 | `200` | 有在途单却收工 `409` |
| `GET /api/couriers/me/delivery-pool` | 待抢配送池快照 | `200` | 非骑手 `403` |
| `GET /api/couriers/me/delivery-pool/event` | 待抢配送池 SSE 流 | `200 text/event-stream` | 非骑手 `403` |
| `GET /api/couriers/me/orders` | 当前骑手已分配与履约中订单 | `200` | 非骑手 `403` |
| `POST /api/couriers/me/orders/{orderId}/claim` | 原子抢单 | `200` | 已被抢、未听单 `409` |
| `POST /api/couriers/me/orders/{orderId}/pickup` | 到店取餐 | `200` | 非本人订单、状态不符 `409` |
| `POST /api/couriers/me/orders/{orderId}/deliver` | 确认送达 | `200` | 非本人订单、状态不符 `409` |

### 更新车型与听单状态

`PATCH /api/couriers/me` 请求示例：

```json
{
  "vehicleType": "EBIKE",
  "isAvailable": false
}
```

两个字段都可以省略。`vehicleType` 仅允许 `BICYCLE`、`EBIKE`、`MOTORCYCLE`，前端可按语言显示对应译文，但提交值与 `V2` 的 `CHECK` 约束保持一致；非法值返回 `400`。

接口返回的在途单数量由 `delivery` 中 `courier_id = 当前骑手 AND delivered_at IS NULL` 的记录汇总得出，不新增或修改 `courier` 表字段。

前端收到抢单 `409` 后必须显示“订单已被其他骑手抢走”，并立即刷新配送池。

## 四、顾客端接口

| 方法与路径 | 说明 | 成功状态 | 关键冲突 |
|---|---|---|---|
| `GET /api/orders/{orderId}/tracking` | 当前用户订单的履约快照，含 `orders.status`、`delivery` 三个时间戳、取餐与收货位置、是否可评价 | `200` | 非本人订单 `403` |
| `GET /api/orders/{orderId}/tracking/event` | 当前用户订单 SSE 流 | `200 text/event-stream` | 非本人订单 `403` |
| `POST /api/orders/{orderId}/reviews` | 送达后提交一次评价与晒图元数据 | `201` | 未送达、非本人、重复评价 `409` |

页面基础订单信息由成员 2 的 `OrderController` 提供；`tracking` 快照专门返回配送进度、取餐门店与收货位置以及评价可用状态。控制器归属已确定：新增的 `OrderTrackingController` 由成员 3 独立维护，负责 `GET /api/orders/{orderId}/tracking` 与 `GET /api/orders/{orderId}/tracking/event`；`ReviewController` 负责 `POST /api/orders/{orderId}/reviews`。追踪快照不并入成员 2 的基础订单接口，避免跨人修改控制器或字段漂移。

### 评价请求示例

```json
{
  "rating": 5,
  "comment": "Very fast delivery.",
  "imageUrls": [
    "quickbite-media/reviews/2026/12/uuid-1.jpg",
    "quickbite-media/reviews/2026/12/uuid-2.jpg"
  ]
}
```

字段与 PDM 的对应关系：

- `rating` 写入 `review.rating`，必须是 `1` 至 `5` 的整数。
- `comment` 写入 `review.comment`，按当前 PDM 可为空，最长 500 字符。
- `imageUrls` 可省略或传空数组，允许 `0` 至 `6` 张；按数组顺序写入 `review_image.image_url` 与 `review_image.sort_order`，每个路径非空且最长 255 字符。
- `review_image.image_id` 由数据库生成，不由客户端提交。

图片由前端先调用成员 1 提供的 `POST /api/files` 上传到 MinIO，再把返回的对象路径交给评价接口。MySQL 只写 `review` 与 `review_image` 路径元数据，不保存二进制。

评价图片规则已冻结：每条评价 `0` 至 `6` 张，允许不上传图片；单张文件不超过 `5 MB`；只接受 `image/jpeg`、`image/png`、`image/webp`。`POST /api/files` 必须检查实际文件签名，不能只信任扩展名或请求中的 `Content-Type`；SVG、GIF 与其他类型一律拒绝。`ReviewController` 负责校验数量、路径长度与 MinIO 前缀归属，超过数量或元数据非法返回 `400` 且不写入评价。

## 五、SSE 频道与鉴权

| 频道键 | 订阅入口 | 连接时鉴权 | 可收到的信号 |
|---|---|---|---|
| `merchant:store:{storeId}` | 商家订单 SSE | 登录用户 + `requireMerchantStore(userId, storeId)` | 该门店已付款及履约订单的状态信号 |
| `customer:order:{orderId}` | 顾客订单 SSE | 登录用户 + `order.user_id == session.userId` | 当前订单的状态信号 |
| `courier:pool` | 骑手配送池 SSE | 登录用户 + 骑手身份校验 | 待抢单新增、被抢走信号 |

连接建立后不得切换频道。商家切换 `?storeId=` 时，前端必须关闭旧 `EventSource`，再连接新门店频道。

## 六、SSE 事件格式

### 1. 订单状态信号

```text
id: <uuid>
event: order-status
retry: 3000
data: {"orderId":1024,"storeId":18,"status":"PREPARING","occurredAt":"2026-12-16T13:40:00Z"}
```

### 2. 待抢池信号

```text
id: <uuid>
event: delivery-pool
retry: 3000
data: {"orderId":1024,"storeId":18,"action":"CLAIMED","occurredAt":"2026-12-16T13:41:00Z"}
```

### 3. 连接就绪握手

```text
event: connected
data: {"connectedAt":"2026-12-16T13:40:00Z"}
```

### 4. 心搏

```text
: heartbeat
```

心搏使用 SSE 注释行，不触发前端业务监听。

### 5. 时间格式

领域事件中的 `occurredAt` 使用 `Instant` 并输出 UTC ISO-8601（`Z` 后缀），前端按浏览器时区展示。应用统一时区固定为 `Asia/Shanghai`：MySQL 容器与会话、JDBC 时间转换及 Java 时区配置保持一致，MySQL `DATETIME` 与 REST 快照字段统一按该时区转换，禁止把无时区字符串直接当成本地时间参与跨端比较。

### 6. 信号内容最小化

- `merchant:store:{storeId}` 与 `customer:order:{orderId}` 只发送 `orderId`、`storeId`、`status`、`occurredAt`；完整金额、地址、菜品明细由 REST 快照获取。
- `courier:pool` 只发送 `orderId`、`storeId`、`action`、`occurredAt`；不包含 `orders.contact_name`、`orders.contact_phone`、`orders.delivery_address`、`orders.remark`。
- 评价提交不额外广播 SSE；评价结果由提交响应和页面状态更新体现。

## 七、`SseHub` 生命周期

- 订阅时创建 `SseEmitter` 并注册到以频道为键的并发集合；单个频道广播时遍历订阅者快照，避免并发修改异常。
- 注册 `onCompletion`、`onTimeout`、`onError` 回调，统一从集合移除连接，防止失效连接泄漏。
- 连接建立后立即发送一次 `connected` 事件；之后每 15 秒发送一次 `: heartbeat`。
- 初始推荐连接超时 `30m`，浏览器依靠 `retry: 3000` 自动重连。重连会重新经过登录与频道鉴权。
- 广播时若某个连接抛出 `IOException` 或已完成，移除该订阅者并继续推送其他连接。
- `SseNotificationListener` 必须吞掉单连接广播异常并记录必要日志，不让 SSE 失败影响已经提交的业务事务。
- 单实例内只维护本 JVM 的 `SseEmitter`；如将来部署多实例，需引入外部事件总线，当前明确不做。

当前部署不引入 Nginx，SSE 直接由同源开发代理转发到 Spring Boot。若未来在 Spring Boot 前增加 Nginx 等反向代理，再关闭 SSE 路径的响应缓冲并设置足够的读超时。
