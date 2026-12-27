# QuickBite 实时履约与 SSE 设计文档

| 项目 | 内容 |
|---|---|
| 文档状态 | 初稿 v0.8 |
| 负责人 | 成员 3 |
| 开发分支 | `docs/sse-design` |
| 适用范围 | 商家订单工作台、骑手工作台、顾客订单实时进度、评价与晒图 |
| 权威来源 | [PROJECT_SPEC.zh-CN.md](../PROJECT_SPEC.zh-CN.md) |

本目录细化成员 3 的实现边界与设计方案。已决事项以项目总规范为准；接口路径、字段、限制和模块归属以本目录的已冻结契约为准，内部实现细节可以调整，但不得破坏这些契约。

## 文档目录

| 文档 | 内容 |
|---|---|
| [01-architecture-and-events.md](./01-architecture-and-events.md) | 成员 3 范围、LDM/PDM 字段对齐、业务约束、后端组件依赖、领域事件契约与发布责任 |
| [02-state-machine-and-transactions.md](./02-state-machine-and-transactions.md) | 订单状态机、配送单数据时机、骑手听单规则、条件更新 SQL 与并发保护、评价事务 |
| [03-api-and-sse-contract.md](./03-api-and-sse-contract.md) | 商家/骑手/顾客 REST 接口、错误约定、SSE 频道鉴权、事件格式与 `SseHub` 生命周期 |
| [openapi.yaml](../../api/openapi/openapi.yaml) | OpenAPI 3.0.3 唯一合并契约（由 `api/openapi/spec/{document,shared,courier,delivery,review}.yaml` 分片生成），可在 Swagger Editor、Postman、Apifox 等工具中导入管理 |
| [04-frontend-realtime.md](./04-frontend-realtime.md) | 快照与 SSE 时序、连接管理器、三个页面交互、SVG 模拟小地图进度展示、多语言 |
| [05-security-testing-and-plan.md](./05-security-testing-and-plan.md) | 鉴权与隐私、后端/数据库/前端测试、联动演示脚本、实施顺序、团队依赖与已冻结契约 |

### 商家端子文档

| 文档 | 内容 |
|---|---|
| [merchant/README.md](./merchant/README.md) | 成员 3 商家订单工作台的范围和边界 |
| [merchant/01-business-flow.md](./merchant/01-business-flow.md) | 商家查看、接单、出餐的业务流程与状态规则 |
| [merchant/02-dependencies-and-boundaries.md](./merchant/02-dependencies-and-boundaries.md) | 成员 3 视角下的外部接口依赖、可并行项与阻塞项 |
| [merchant/03-implementation-now.md](./merchant/03-implementation-now.md) | 当前不等待即可实施的事项和建议顺序 |
| [merchant/04-acceptance-and-testing.md](./merchant/04-acceptance-and-testing.md) | 商家端单元、集成、API、前端和三端验收用例 |

## 建议阅读顺序

1. 先读 [模块架构与领域事件](./01-architecture-and-events.md)，确认职责边界和事件解耦方式。
2. 再读 [状态机与并发事务设计](./02-state-machine-and-transactions.md)，确认状态边界、抢单原子性与写入范围。
3. 契约评审时对照 [API 与 SSE 契约](./03-api-and-sse-contract.md)。
4. 前端实现前阅读 [前端实时交互与页面设计](./04-frontend-realtime.md)。
5. 联调与验收时使用 [安全、测试与实施计划](./05-security-testing-and-plan.md)。
6. 实现商家订单工作台前阅读 [商家端子文档](./merchant/README.md)。

## 模块范围速览

- 前端路由：`/merchant/orders`、`/courier`、`/orders/:id`
- 后端模块：`MerchantOrderController`、`CourierController`、`OrderTrackingController`、`ReviewController`、`SseNotificationListener`、`SseHub`
- 主责写表：`courier`、`delivery`、`review`、`review_image`，并在 `PAID` 之后的条件事务内推进 `orders.status` 与 `orders.updated_at`
- 核心原则：单一订单状态机、事务提交后再推送、快照优先且 SSE 作为最小刷新信号、显式门店鉴权

## 已冻结契约

- 事件 record 包名：`com.quickbite.modules.order`（`OrderStatusChangedEvent`）与 `com.quickbite.modules.delivery`（`DeliveryPoolChangedEvent`）
- 应用统一时区：`Asia/Shanghai`
- 骑手车型：`BICYCLE`、`EBIKE`、`MOTORCYCLE`
- 评价图片：每条评价 `0` 至 `6` 张，允许不上传图片；单张不超过 `5 MB`；仅允许 `image/jpeg`、`image/png`、`image/webp`
- SSE 路径后缀：`/event`
- 顾客追踪控制器：新增 `OrderTrackingController`，由成员 3 独立维护
- 反向代理：当前部署不引入 Nginx

完整契约记录在 [05-security-testing-and-plan.md](./05-security-testing-and-plan.md) 的“已冻结契约”一节。

## 变更记录

| 版本 | 日期 | 说明 |
|---|---|---|
| v0.8 | 2026-12-25 | 按业务概念重划模块包（事件迁至 `com.quickbite.modules.{order,delivery}`），OpenAPI 迁至 `api/openapi/spec/` 分片并自动合并 `api/openapi/openapi.yaml` |
| v0.7 | 2026-12-24 | 新增 `docs/SSE/merchant` 子目录，拆分成员 3 商家端业务流程、依赖边界、实施项与验收测试 |
| v0.6 | 2026-12-23 | 新增 OpenAPI 3.0.3 机器可读契约，覆盖 15 个 REST/SSE 操作 |
| v0.5 | 2026-12-17 | 冻结事件包、时区、车型枚举、评价图片限制与不引入 Nginx 的部署决定 |
| v0.4 | 2026-12-17 | 确认 SSE 接口统一使用 `/event` 后缀，移出待冻结事项 |
| v0.3 | 2026-12-17 | 确认新增由成员 3 维护的 `OrderTrackingController`，顾客追踪快照与订单 SSE 由其独立承载 |
| v0.2 | 2026-12-17 | 对齐当前 LDM/PDM：统一 `orders.order_id`、`updated_at`、`review.comment`、`review_image.sort_order` 与物理字段约束 |
| v0.1 | 2026-12-16 | 拆分为索引与 5 篇专题设计文档，覆盖架构事件、状态事务、API/SSE、前端实时交互及安全测试计划 |
