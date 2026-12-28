# QuickBite — 外卖点餐与实时履约平台

[English](./README.md) | **简体中文**

**数据库系统（1500370003）** 课程大作业项目——基于 **MySQL 8.4 LTS** 与 **MinIO** 构建的外卖点餐、两步收银结算、多端实时履约及门店经营数据分析 Web 系统。

![QuickBite 核心业务链路与四人分工](./docs/assets/core-workflow.zh-CN.png)

## 技术栈概览

- **前端**：Vue 3、TypeScript、Vue Router 4.6、TanStack Vue Query 5、Vercel UI SDK（`@ui-sdk/vue`）、Tailwind CSS 4、自定义 CSS、内置 `EN | 中文` 界面切换（默认 `EN`）、原生 `EventSource`（SSE）
- **后端**：Java 21、Spring Boot 3.5（`Spring Web`、`JdbcClient` 原生显式 SQL、`Flyway` 数据库版本迁移、`ApplicationEvent` 领域事件解耦 `SseEmitter`、`BCrypt` + `HttpSession` Cookie 会话鉴权、统一 `{ code, message, data }` 响应契约）
- **关系数据库**：MySQL 8.4 LTS（`mysql:8.4`，13 张 3NF 规范化业务表，采用 `VARCHAR(32) + CHECK` 状态约束，原生支持 `INTERSECT` / `EXCEPT`，完整覆盖 9 大类复杂 SQL 查询）
- **对象存储**：MinIO（`cgr.dev/chainguard/minio`，无状态存储菜品图片与一评多图晒图文件；后端首次上传时自动创建配置的桶，MySQL 仅存路径元信息）
- **正向建模与容器编排**：Navicat Data Modeler（兼容 PowerDesigner / ERwin：LDM → 3NF → PDM → 三段式 DDL）、Docker Compose

## 项目文档

- **需求边界、已决事项、13 表模型、四人分工表与开发规范**：[docs/PROJECT_SPEC.zh-CN.md](./docs/PROJECT_SPEC.zh-CN.md)（[English](./docs/PROJECT_SPEC.md)）

## Android APK

Android 工程使用 Capacitor，由一个 Android 项目构建三个角色端 debug APK：

- `com.quickbite.customer`
- `com.quickbite.courier`
- `com.quickbite.merchant`

三个 APK 都从 `CAPACITOR_SERVER_URL` 加载同一前端服务，因此 `/api`、Session Cookie 和 SSE 保持同源。真机测试时填写宿主机局域网地址，例如：

```bash
make android-debug CAPACITOR_SERVER_URL=http://192.168.1.10:5173
```

构建产物位于 `frontend/android/app/build/outputs/apk/{customer,courier,merchant}/debug/`。本机需要 Android SDK API 37。
