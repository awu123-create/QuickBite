# QuickBite — 外卖点餐与实时履约平台

[English](./README.md) | **简体中文**

**数据库系统（1500370003）** 课程大作业项目——基于 **MySQL 8.4 LTS** 与 **MinIO** 构建的外卖点餐、多端实时履约及复杂 SQL 统计分析 Web 系统。

![QuickBite 核心业务链路与四人垂直分工](./docs/assets/core-workflow.zh-CN.png)

## 技术栈概览

- **前端**：Vue 3、Vue Router 4、Tailwind CSS 4、自定义 CSS/JS、内置 `EN | 中文` 界面切换（默认 `EN`）、原生 `EventSource`（SSE）
- **后端**：Java 21、Spring Boot 3.5（`Spring Web`、`JdbcClient` 原生显式 SQL、`SseEmitter`、`BCrypt` + `HttpSession` Cookie 会话鉴权）
- **关系数据库**：MySQL 8.4 LTS（`mysql:8.4`，14 张规范化业务表，原生支持 `INTERSECT` / `EXCEPT`，覆盖 9 大类复杂 SQL 查询）
- **对象存储**：MinIO（`minio/minio`，兼容 S3 协议存储菜品图片、评价晒图与富文本，MySQL 仅存路径元信息）
- **建模与容器编排**：PowerDesigner / ERwin（LDM & PDM）、Docker Compose

## 项目文档

- **项目方案、四人垂直分工表与开发规范**：[docs/PROJECT_SPEC.zh-CN.md](./docs/PROJECT_SPEC.zh-CN.md)（[English](./docs/PROJECT_SPEC.md)）
