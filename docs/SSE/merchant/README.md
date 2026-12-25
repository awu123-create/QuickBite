# 成员 3 商家端：商家订单工作台

[返回 SSE 文档目录](../README.md)

| 项目 | 内容 |
|---|---|
| 负责人 | 成员 3 |
| 对应前端路由 | `/merchant/orders` |
| 对应后端模块 | `MerchantOrderController`、商家订单查询与状态事务、`SseHub`、`SseNotificationListener` |
| 主责写入 | `orders` 的 `PREPARING / READY` 状态推进、`delivery` 创建 |
| 只读依赖 | `orders`、`order_item`、`store`、`merchant_store`、`app_user` |
| 不负责 | 商家注册登录、门店/菜单后台、顾客下单付款、骑手取送、经营看板 |

本目录只讨论成员 3 在商家端的职责。商家端工作台不是完整的商家后台，它只覆盖从已付款订单进入门店视角，到商家接单、出餐并创建配送任务这一段业务链路。

## 文档目录

| 文档 | 内容 |
|---|---|
| [01-business-flow.md](./01-business-flow.md) | 商家订单工作台业务流程、状态流转、页面交互与业务边界 |
| [02-dependencies-and-boundaries.md](./02-dependencies-and-boundaries.md) | 本模块需要的外部契约、当前可做与阻塞项 |
| [03-implementation-now.md](./03-implementation-now.md) | 当前无需外部联调即可完成的开发项与建议顺序 |
| [04-acceptance-and-testing.md](./04-acceptance-and-testing.md) | 成员 3 负责模块的单元、MySQL 集成、API、前端与联调验收测试 |

## 相关契约

- [API 与 SSE 契约](../03-api-and-sse-contract.md)
- [状态机与并发事务设计](../02-state-machine-and-transactions.md)
- [前端实时交互与页面设计](../04-frontend-realtime.md)
- [OpenAPI 机器可读契约](../../../api/openapi/openapi.yaml)
- [项目总规范](../../PROJECT_SPEC.zh-CN.md)

## 一句话边界

成员 3 负责“商家看到已付款订单，并在同一授权门店内完成接单、出餐和出餐建配送单”。账号、门店菜单和经营看板只作为外部输入或外部页面，不在本目录展开实现细节。
