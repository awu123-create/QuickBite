# 安全、测试与实施计划

[返回目录](./README.md)

本文定义成员 3 的安全与隐私边界、测试验收标准、三端联动演示脚本、实施顺序、团队依赖和已冻结契约。

## 一、鉴权、安全与隐私

- 登录鉴权沿用 `BCrypt` + Spring `HttpSession`，SSE 通过同源 Cookie 自动携带会话，不在 URL 中传递令牌。
- 商家所有 REST 与 SSE 入口必须在建立连接或执行查询前调用 `requireMerchantStore`；写 SQL 附带 `store_id` 条件。
- 骑手接口通过 Session 中的用户身份定位 `courier`，不信任请求体传入的 `courierId`。
- 顾客订阅订单流前校验 `orders.user_id` 与当前用户一致；`tracking` 快照同样校验所有权。
- `courier:pool` 不广播 `orders.contact_name`、`orders.contact_phone`、`orders.delivery_address`、`orders.remark` 和评价内容。
- 评价图片单张不超过 `5 MB`，只接受实际文件签名匹配的 `image/jpeg`、`image/png`、`image/webp`，拒绝 SVG、GIF 和伪造 `Content-Type`；路径必须属于受控 MinIO 桶和前缀，禁止把任意外部 URL 直接写入数据库。
- 业务错误只返回稳定错误码和可读消息，不把 SQL、表名、堆栈或内部异常暴露给前端。
- 日志记录 `eventType`、`orderId`、`storeId`、频道与订阅者数量，不记录完整地址、电话或评价正文。
- 操作 `409` 不回显其他骑手、其他门店或其他顾客的信息。

## 二、后端单元测试

- 订单状态转换表覆盖所有合法与非法跳转。
- `SseNotificationListener` 在事务提交后触发，回滚时不触发。
- 事件 record 位于 `com.quickbite.modules.order` 与 `com.quickbite.modules.delivery` 根包，事件字段与发布、路由契约一致。
- `SseHub` 频道注册、广播、异常连接剔除、超时与完成回调正确执行。
- 事件路由满足：
  - `PAID` 通知对应门店与该订单顾客。
  - `CANCELLED` 只通知该订单顾客。
  - `PREPARING`、`READY`、`DELIVERING`、`DELIVERED` 通知对应门店与该订单顾客。
  - `DeliveryPoolChangedEvent` 只广播到待抢池。
- `SseHub` 广播时单个订阅者抛错不会中断其他连接广播。

## 三、MySQL 8.4 集成与并发测试

并发测试在真实 MySQL 8.4 上运行，不使用 H2 模拟锁与条件更新语义：

1. 两名骑手同时抢同一订单：仅一人收到成功，另一人收到 `409`，`delivery` 中只有一个 `courier_id`。
2. 休息中的骑手抢单返回 `409`；骑手切换休息与抢单并发执行时，不会出现“已休息但抢单成功”。
3. 有未送达在途单时切换休息返回 `409`；送达后可正常切换。
4. 并发出餐请求只创造一个 `delivery`，其 `created_at`、`updated_at` 非空；每次成功推进状态都刷新 `orders.updated_at` 或 `delivery.updated_at`。非法及重复的 `accept`、`ready`、`pickup`、`deliver` 均返回 `409`。
5. 事务内后续写入失败时整体回滚，且不会收到 SSE 事件。
6. 商家 A 无法读取或订阅商家 B 的门店数据；非订单所有者无法连接订单流。
7. 同一订单重复评价返回 `409`；`review.rating`、`review.comment` 以及 `review_image.image_url`、`sort_order` 与请求一一对应，`image_id` 由数据库生成。
8. 未送达订单不能评价；`imageUrls` 为空或为 6 张时可正常提交，7 张时返回 `400`；单张超过 `5 MB`、SVG、GIF 或伪造类型均在上传入口被拒绝，且不写入评价或 `review_image`。
9. `vehicle_type` 仅接受 `BICYCLE`、`EBIKE`、`MOTORCYCLE`；接口与数据库 `CHECK` 均拒绝其他值，合法值可完成注册、查询和修改。
10. 在 `Asia/Shanghai` 配置下，SQL `NOW()`、Java `DATETIME` 映射与 `Instant` 转换无 8 小时偏移，SSE `occurredAt` 输出 UTC `Z` 时间。

建议使用 `ExecutorService` + `CountDownLatch` 让多个线程同时进入事务入口，再通过 JDBC 检查最终数据库记录与 HTTP 响应。

## 四、前端与端到端验收

- 商家切换门店后旧 `EventSource` 已关闭，旧门店事件不会污染新门店页面。
- 页面先收到 REST 快照，再建立 SSE；`connected` 后补偿拉取一次，不遗漏窗口期事件。
- 事件在快照刷新过程中到达时，刷新完成后会补拉一次，旧响应不会覆盖新状态。
- 断网重连后无需刷新整页即可恢复状态。
- 两个骑手浏览器同时抢同一订单，一个成功，另一个看到明确失败提示并刷新配送池。
- 顾客页面的状态进度条、真实地图位置与评价资格随订单状态正确变化。
- 默认界面为英文，切换中文后关键文案完整；页面中不存在裸 SQL。
- 有在途单时前端禁用休息开关，非骑手或越权访问不显示业务数据。
- 骑手车型下拉框只展示 `BICYCLE`、`EBIKE`、`MOTORCYCLE` 对应的双语选项；评价表单允许 0 至 6 张、单张不超过 5 MB 的 JPEG/PNG/WebP，并拒绝 SVG/GIF。

## 五、三端联动演示脚本

1. 商家注册/登录并打开订单工作台 SSE。
2. 顾客下单并完成支付，商家页面无需刷新即可看到新订单。
3. 商家接单备餐并标记出餐，骑手待抢池实时出现新单。
4. 两名骑手同时抢单，只有一名成功，另一名收到冲突提示且待抢池刷新。
5. 骑手取餐、确认送达，顾客状态条与真实地图模块中的位置和路线实时推进。
6. 顾客提交星级评价与多张图片，商家可读取相应评价数据。

## 六、实施顺序

1. **契约对齐**：按已冻结的事件包、SSE 事件名、REST 路径、字段、枚举和上传限制对齐实现与错误码。
2. **后端骨架**：`SseHub`、`SseNotificationListener`、频道鉴权与连接清理，配套单元测试。
3. **履约事务**：商家接单/出餐、骑手状态/抢单/取送、评价事务及并发集成测试。
4. **顾客追踪**：在 `OrderTrackingController` 中实现带取送位置的 `tracking` 快照与订单 SSE，完成真实地图模块接入与评价提交。
5. **页面联调**：商家工作台、骑手工作台、顾客追踪页及三端联动演示。
6. **交付打磨**：双语、错误状态、演示脚本、英文 Report 界面体验章节与英文 PPT。

## 七、团队依赖

| 依赖方 | 需要提供的契约 | 说明 |
|---|---|---|
| 成员 4 | 按当前 LDM/PDM 产出的 `V1/V2` Flyway；车型 `CHECK` 固定为 `BICYCLE`、`EBIKE`、`MOTORCYCLE` | 表名、主键和外键已按当前 PDM 对齐，车型值与接口及种子数据一致 |
| 成员 1 | `AuthService.requireMerchantStore`、骑手身份与 Session 约定、`POST /api/files` 与 `StorageService` | 负责鉴权、图片上传；执行单张 `5 MB`、JPEG/PNG/WebP 文件签名与 MinIO 路径校验 |
| 成员 2 | 付款事务发布 `OrderStatusChangedEvent(PAID)`、取消事务发布 `CANCELLED`、订单基础查询契约 | 成员 2 不得直接调用 `SseHub` |
| 成员 3 | 事件契约、`SseHub`、履约事务、新增的 `OrderTrackingController`、评价接口、三个前端页面、并发测试 | 负责本目录设计文档与实现 |

## 八、已冻结契约

第一轮契约评审已完成，当前无待冻结事项。后续实现不得破坏以下约定：

| 项目 | 已冻结决定 |
|---|---|
| 事件 record | `com.quickbite.modules.order.OrderStatusChangedEvent(long orderId, long storeId, String status, Instant occurredAt)` 与 `com.quickbite.modules.delivery.DeliveryPoolChangedEvent(long orderId, long storeId, String action, Instant occurredAt)` |
| 应用统一时区 | `Asia/Shanghai`；MySQL 容器/会话、JDBC 转换与 Java 配置保持一致；`occurredAt` 以 UTC `Instant` 输出 `Z` 后缀，前端按浏览器时区展示 |
| 骑手车型 | `vehicle_type` 只允许 `BICYCLE`、`EBIKE`、`MOTORCYCLE`；数据库 `CHECK`、服务层校验、前端选项与英文种子数据使用同一组值 |
| 评价图片 | 每条评价 `0` 至 `6` 张，允许为空；单张不超过 `5 MB`；仅允许实际文件签名匹配的 `image/jpeg`、`image/png`、`image/webp`；拒绝 SVG、GIF 与伪造类型 |
| 控制器归属 | 新增 `OrderTrackingController` 由成员 3 独立维护；成员 2 的 `OrderController` 负责基础订单查询、下单、付款与取消；`ReviewController` 负责评价提交 |
| SSE 路径 | 本模块所有 SSE 接口统一以 `/event` 结尾 |
| 反向代理 | 当前部署不引入 Nginx；若未来增加，再配置关闭 SSE 响应缓冲并设置足够读超时 |
