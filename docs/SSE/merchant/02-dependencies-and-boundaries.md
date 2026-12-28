# 商家端外部契约与职责边界

[返回商家端子目录](./README.md) · [业务流程](./01-business-flow.md) · [当前可实施项](./03-implementation-now.md)

## 一、成员 3 本模块负责

- `MerchantOrderController` 的商家订单快照、接单、出餐和门店订单 SSE 入口。
- 当前授权门店的订单查询、订单明细批量读取和状态筛选。
- `PAID -> PREPARING`、`PREPARING -> READY` 状态事务。
- 出餐事务内创建唯一 `delivery` 记录。
- `SseHub`、`SseNotificationListener` 及商家门店频道刷新信号。
- 商家端订单业务、并发出餐、回滚和 SSE 生命周期测试。

## 二、需要外部提供的最小契约

本模块只声明需要的输入和返回，不规定外部模块内部如何实现。

| 外部能力 | 本模块需要的契约 | 对成员 3 的影响 |
|---|---|---|
| 登录态与角色 | 请求能解析出当前登录用户；未登录返回 `401`，非商家返回 `403` | 阻塞 Controller 的最终安全接线，不阻塞 Service 与 SSE 核心 |
| 门店授权上下文 | 给定 `storeId` 能判断当前商家是否有管理权；无权限返回 `403` | 阻塞商家 REST/SSE 入口，不阻塞以 `storeId` 为参数的内部服务测试 |
| 授权门店列表 | `GET /api/merchant/stores` 返回当前账号拥有的门店；`POST` 新增后续连锁门店 | 已接通，页面不再要求手工输入门店 ID |
| 已付款输入事件 | 订单结算成功后提供 `OrderStatusChangedEvent(PAID)`；事件使用 `com.quickbite.modules.order` 契约 | 阻塞“新付款订单无需刷新出现”的联调，不阻塞种子订单与受控事件测试 |
| 前端公共壳 | 提供路由挂载点、全局布局、默认英文/中文切换和统一 API 客户端 | 阻塞 `/merchant/orders` 的最终路由接入，不阻塞页面数据和 EventSource 逻辑开发 |
| 数据库 | 已合入的 MySQL 8.4 `orders`、`order_item`、`delivery`、`merchant_store` 表和索引 | 已就绪，无需等待 |

## 三、输入契约的稳定性要求

### 1. 事件输入

- 事件 record 必须来自 `com.quickbite.modules.order`（`OrderStatusChangedEvent`）与 `com.quickbite.modules.delivery`（`DeliveryPoolChangedEvent`）。
- `OrderStatusChangedEvent` 的字段固定为 `orderId`、`storeId`、`status`、`occurredAt`。
- `occurredAt` 使用 UTC `Instant`；SSE 输出使用 ISO-8601 `Z` 时间。
- 发布方不能在数据库写入前发布事件，不能直接调用 `SseHub`；本模块在 `AFTER_COMMIT` 后消费。

### 2. 鉴权输入

- 商家接口首先校验登录用户和角色。
- 每个商家接口和 SSE 入口都要校验目标 `storeId` 授权。
- 本模块不信任客户端传入的当前用户、角色或未经验证的门店 ID。
- 本模块不在 `HttpSession` 中保存可变的“当前门店”，门店只由路径或查询参数显式传入。

### 3. 门店上下文

- 后端订单查询和写入均按 `store_id = :storeId` 收敛。
- 商家页面从当前账号的授权门店列表选择 `storeId`；没有 query 或 query 不属于当前账号时使用第一家授权门店。
- 切换门店时，旧门店的 SSE 连接和未完成请求必须失效。

## 四、本模块不负责

- 不实现登录、注册、密码校验、Session Cookie 或角色管理。
- 订单工作台本身不实现门店资料、多店授权和菜单分类/菜品管理；多门店列表与新增由 `MerchantStoreController` 提供。
- 不实现顾客下单、锁单、付款和未付取消。
- 不实现骑手抢单、取餐和送达。
- 不实现经营看板和九类复杂 SQL 查询。
- 不写成员 3 职责外的 Controller；遇到跨模块缺口时只记录契约问题并协调，不直接修改其他模块实现。

## 五、可并行与阻塞关系

| 工作 | 当前状态 |
|---|---|
| `SseHub`、监听器、事件路由 | 可立即实施，不需要外部接口 |
| 订单快照 SQL、DTO、批量明细 | 可立即实施，直接使用已合入数据库 |
| 接单/出餐事务、配送单唯一性、事务事件 | 可立即实施，使用种子订单和受控测试事件 |
| 商家 REST/SSE Controller 鉴权接线 | 等共享鉴权与门店上下文契约稳定 |
| `/merchant/orders` 最终路由和门店切换器 | 等前端公共壳与授权门店列表稳定 |
| 顾客付款后新订单实时出现 | 等已付款输入事件接入 |
| 经营看板 | 不是本模块依赖，也不阻塞本模块 |
