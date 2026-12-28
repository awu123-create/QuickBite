# 商家端订单工作台业务流程

[返回商家端子目录](./README.md) · [状态机与事务](../02-state-machine-and-transactions.md) · [API 契约](../03-api-and-sse-contract.md)

## 一、业务目标

商家登录后，在 `/merchant/orders` 查看当前授权门店的已付款订单。订单收到付款后，工作台通过 SSE 收到刷新信号，重新拉取订单快照；商家完成接单备餐和标记出餐后，订单进入 `PREPARING`、`READY`，并在出餐事务内创建唯一配送任务供骑手抢单。

本模块以 **REST 快照为最终数据来源，SSE 为最小刷新信号**。任何 SSE 事件都不能代替订单权限校验、订单完整明细或数据库最终状态。

## 二、参与方

| 参与方 | 职责 |
|---|---|
| 商家浏览器 | 显示门店订单、接收 SSE 信号、调用快照与接单/出餐接口 |
| 共享鉴权与门店上下文 | 向本模块提供已登录商家身份和 `storeId` 授权判断结果 |
| 已付款输入事件 | 订单结算成功后提供 `OrderStatusChangedEvent(PAID)` 领域事件 |
| 商家订单服务（本模块） | 查询当前门店订单、`PAID -> PREPARING`、`PREPARING -> READY`、同事务创建 `delivery` |
| `SseHub` 与监听器（本模块） | 维护连接，在事务提交后广播最小 `order-status` 信号 |
| MySQL 8.4 | 保存订单、订单明细、门店授权与配送记录 |

## 三、主要流程

### 1. 进入工作台

1. 商家已登录，Session 角色为 `MERCHANT`。
2. 页面调用 `GET /api/merchant/stores` 获取当前账号拥有的门店；通过 `?storeId=` 选择当前门店，未提供或参数不属于当前商家时自动选择第一家授权门店。
3. 同一商家账号可拥有多家门店，注册时创建首店，后续通过 `POST /api/merchant/stores` 新增门店。
4. 所有订单请求都使用 `/api/merchant/stores/{storeId}/orders...`，本模块必须通过共享鉴权能力重新校验门店授权，不信任前端传来的 `storeId`。
5. 页面先请求 `GET /api/merchant/stores/{storeId}/orders` 获取快照。
6. 快照成功后建立 `GET /api/merchant/stores/{storeId}/orders/event` SSE 连接。

### 2. 新付款订单到达

1. 订单结算链路完成付款后，提供 `OrderStatusChangedEvent(PAID)` 领域事件。
2. 本模块监听器只在输入事务提交后向 `merchant:store:{storeId}` 广播 `order-status`。
3. 其他模块不直接操作 `SseHub`，本模块只消费公开事件契约。
4. 商家页面收到信号后重新请求当前门店快照，而不是直接拼接订单明细。
5. 若新订单不满足当前筛选条件，则页面刷新后不显示该订单。

### 3. 商家接单备餐

1. 商家点击“接单备餐”，前端锁定该订单的操作按钮。
2. 请求 `POST /api/merchant/stores/{storeId}/orders/{orderId}/accept`。
3. 服务端在同一事务中执行 `orders.status: PAID -> PREPARING` 的条件更新。
4. 只有受影响行数为 1 才成功；否则返回 `409`，前端重新拉快照并提示订单状态已变化。
5. 成功事务提交后发布 `OrderStatusChangedEvent(PREPARING)`。
6. 响应返回最新订单摘要，工作台用响应快照校正界面。

### 4. 商家标记出餐

1. 商家点击“标记出餐”，前端锁定该订单的按钮。
2. 请求 `POST /api/merchant/stores/{storeId}/orders/{orderId}/ready`。
3. 服务端在同一本地事务中执行：
   - 条件更新 `orders.status: PREPARING -> READY` 并刷新 `updated_at`；
   - 向 `delivery` 插入一条以 `order_id` 为主键的配送记录，写入 `created_at`、`updated_at`，`courier_id` 与配送时间戳保持 `NULL`。
4. 任一写入失败必须整体回滚；重复或并发出餐请求只能有一个成功，其余返回 `409`。
5. 事务提交后发布：
   - `OrderStatusChangedEvent(READY)`；
   - `DeliveryPoolChangedEvent(CREATED)`。
6. 商家页面收到刷新信号后重拉当前门店快照，展示“待取餐/待配送”状态。

### 5. 后续履约

- 骑手抢单、取餐和送达属于后续履约链路；其结果通过 `order-status` 刷新商家工作台，本模块不执行这些动作。
- 商家工作台只读展示 `DELIVERING`、`DELIVERED`；不能代替骑手执行取餐或送达。
- 已付款订单不支持商家拒单、退款或取消，这是项目已冻结的 v1 边界。

## 四、时序图

```mermaid
sequenceDiagram
    participant M as 商家浏览器
    participant API as 商家订单 API
    participant DB as MySQL
    participant P as 已付款输入事件
    participant L as SSE监听器

    M->>API: GET /merchant/stores/{storeId}/orders
    API->>DB: 授权门店订单快照
    DB-->>M: 返回订单与明细
    M->>API: GET .../orders/event
    API-->>M: connected
    M->>API: connected 后补偿快照
    P->>DB: 更新订单为 PAID 并提交
    P-->>L: OrderStatusChangedEvent(PAID)
    L-->>M: order-status(PAID)
    M->>API: 重新获取快照
    M->>API: POST accept
    API->>DB: 条件更新 PAID -> PREPARING
    API-->>L: OrderStatusChangedEvent(PREPARING)
    M->>API: POST ready
    API->>DB: 条件更新 PREPARING -> READY + 插入 delivery
    API-->>L: OrderStatusChangedEvent(READY) + DeliveryPoolChangedEvent(CREATED)
    M->>API: 重新获取快照
```

## 五、状态与操作边界

| 当前状态 | 商家可操作 | 结果 |
|---|---|---|
| `PAID` | 接单备餐 | `PREPARING`，发布状态事件 |
| `PREPARING` | 标记出餐 | `READY`，同事务创建 `delivery`，发布状态与配送池事件 |
| `READY` | 无后续商家动作 | 等待骑手抢单与取餐 |
| `DELIVERING` | 只读查看 | 等待骑手确认送达 |
| `DELIVERED` | 只读查看 | 订单完成 |
| `PENDING_PAYMENT` | 不展示、不处理 | 尚未进入商家履约阶段 |
| `CANCELLED` | 不展示、不处理 | 未付款订单取消，不进入商家工作台 |

## 六、页面交互规则

- 默认展示 `PAID`、`PREPARING`、`READY`、`DELIVERING`、`DELIVERED` 五组订单，可按状态筛选。
- 门店切换必须先关闭旧 `EventSource`、清空旧订单列表、增加请求代次，再拉新门店快照并建立新连接；旧门店的异步响应和事件必须丢弃。
- 页面先快照、后 SSE；收到 `connected` 后必须补偿拉取一次快照，弥补快照与建连之间的时间窗口。
- 快照请求进行期间收到事件时，设置 `dirty` 标记；当前请求完成后只补拉一次，不能丢失事件或让旧响应覆盖新状态。
- `409` 表示非法状态或并发失败，前端必须重新拉快照并给出状态变化提示；页面对应操作按钮在请求期间禁用。
- 主内容只展示业务字段与状态，不展示裸 SQL、表名或内部异常堆栈。

## 七、明确不做

- 不做商家注册、登录和 Session 管理，只消费共享鉴权上下文。
- 订单工作台不实现门店新增/修改或分类与菜品管理，只消费当前账号的授权门店列表和显式 `storeId`。
- 不做顾客下单、付款和未付取消，只消费已付款输入事件。
- 不做骑手抢单、取餐和送达；它们属于本模块之外的履约动作。
- 不做经营看板与九类查询。
- 不在数据库存储订单状态以外的第二套配送状态枚举；履约状态由 `orders.status` 和 `delivery` 时间戳表达。
