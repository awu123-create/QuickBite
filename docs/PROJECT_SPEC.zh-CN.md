# QuickBite 外卖点餐平台 · 项目方案与开发规范

[English](./PROJECT_SPEC.md) | **简体中文** · [返回仓库首页](../README.zh-CN.md)

---

## 一、核心链路图

![QuickBite 核心业务链路与四人垂直分工](./assets/core-workflow.zh-CN.png)

---

## 二、选定的技术栈

| 层级 | 选型 | 用途与约定 |
|---|---|---|
| **前端** | Vue 3 + Vue Router 4 + Tailwind CSS 4 + 原生 CSS/JS | 单页应用，保留自定义样式与原生表单校验；内置轻量 `EN \| 中文` 界面文案切换（默认 `EN`） |
| **后端** | Java 21 + Spring Boot 3.5（Spring Web + `JdbcClient`） | 显式编写原生 SQL 并映射 Java `record`，不引入隐藏 SQL 的重型 ORM |
| **登录鉴权** | `BCrypt` + Spring `HttpSession`（`HttpOnly; SameSite=Lax` Cookie） | 同源代理下普通 `fetch` 请求与浏览器原生 `EventSource` 自动携带登录会话 |
| **实时推送** | Spring `SseEmitter` + 浏览器原生 `EventSource`（SSE） | 覆盖顾客跟踪页、商家新订单工作台、骑手待抢订单池三端实时推送，替代定时轮询 |
| **关系数据库** | MySQL 8.4 LTS（Docker 镜像 `mysql:8.4`，`InnoDB`，`utf8mb4`） | 存储 14 张业务关系表、短评摘要与多媒体 URL 元信息；原生支持 `INTERSECT` / `EXCEPT` |
| **对象存储** | MinIO（Docker 镜像 `minio/minio`，兼容 S3 协议） | 存储商家上传的菜品图片、顾客评价晒图与富文本长内容 |
| **建模与编排** | PowerDesigner / ERwin + Docker Compose | 产出 LDM / PDM 与三段式 MySQL DDL；一键拉起 `mysql:8.4` 与 `minio` 容器 |

---

## 三、四人分工表

| 成员 | 负责业务链路 | 独占前端路由 | 独占后端模块与写主表 | 建模与课程交付物 |
|---|---|---|---|---|
| **成员 1**<br>账号与菜单后台 | 注册登录与会话鉴权 → 个人资料与收货地址维护 → 商家分类与菜品管理（含图片传 MinIO） | `/login`<br>`/profile`<br>`/merchant/menu` | **模块**：`AuthController`、`AddressController`、`CatalogController`、`MerchantMenuController`、`AuthService`、`StorageService`<br>**写主表（7 张）**：`app_user`、`customer_address`、`restaurant`、`branch`、`staff`、`menu_category`、`menu_item` | • 用户管理（10 分）与实体完整 CRUD（10 分）实现<br>• 英文 Report Part 1（需求分析与角色用例，10 分） |
| **成员 2**<br>点餐与结算支付 | 首页搜店/搜菜 → 门店选菜卡片步进器 ⇄ 购物车确认结算 → 支付落库 → 历史订单列表 | `/`<br>`/branches/:id`<br>`/cart`<br>`/orders` | **模块**：`CartController`、`OrderController`、共享 `OrderStateService`<br>**写主表（4 张）**：`cart_item`（含 `branch_id`）、`orders`、`order_item`、`payment` | • 下单+明细+支付+清购物车单事务控制与价格快照<br>• 英文 Report 系统架构与交易事务设计章节 |
| **成员 3**<br>履约 SSE 跟踪与评价 | 商家实时收单备餐 → 骑手实时抢单取送 → 顾客 SSE 进度条与骑手小地图 → 送达同页评价（晒图/长评存 MinIO） | `/merchant/orders`<br>`/courier`<br>`/orders/:id` | **模块**：`MerchantOrderController`、`CourierController`、`ReviewController`、`SseHub`<br>**写主表（3 张）**：`courier`、`delivery`、`review` | • 三端实时联动演示（10 分）与原子抢单校验<br>• 英文 Report 界面体验章节 + 英文汇报 PPT（10 分） |
| **成员 4**<br>建模与九类 SQL | LDM/PDM 建模与 3NF 规范化推导 → 三段式 MySQL 脚本与英文种子数据 → 九类复杂 SQL 实时分析页 | `/stats` | **模块**：`StatsController`<br>**表权限**：只读查询全部 14 张表（不写业务表），担任 `schema.sql` 与 `seed.sql` 唯一维护人 | • LDM + 3NF + PDM（30 分）<br>• 三段式 DDL + 九类 SQL 查询结果（30 分）<br>• 英文 Report Part 2 & 3 撰写与全文统稿 |

*注：小组组长负责在截止前统一核验英文报告（含答题纸封面全员签名附件）、代码与英文 PPT，按 `TeamName_AssignmentName.zip` 命名提交。*

---

## 四、开发规范

### 1. 模块与数据写入边界
- **单页单主、单表单主**：每人仅修改自己名下的 `View.vue` 与 `Controller`，仅对自己名下的数据表执行 `INSERT / UPDATE / DELETE`；跨模块查询可做只读 `JOIN`。
- **唯一跨模块状态入口**：支付后推进订单主状态（`PAID → PREPARING → READY → DELIVERING → DELIVERED`）统一调用第 0 天冻结的 `OrderStateService`，禁止在外部直接手写 `UPDATE orders SET status = ...`。
- **关系库与对象存储边界**：图片、评价晒图及富文本长内容统一经 `POST /api/files` 写入 MinIO Bucket，MySQL 表（如 `menu_item.image_url`、`review.media_url`）仅保存访问路径元信息，严禁在 MySQL 中使用 `BLOB` 存储文件。

### 2. 数据库 DDL、SQL 与种子数据规范
- **三段式 MySQL DDL**：`db/schema.sql` 由成员 4 统一维护，严格按评分要求拆分为 `CREATE TABLE`、`ALTER TABLE`（主外键与 `UNIQUE` / `CHECK` 约束）、`CREATE INDEX` 三段，确保与 PowerDesigner / ERwin 导出的 PDM 一致。
- **显式原生 SQL**：所有业务读写与 `/stats` 九类查询均使用可读的原生 SQL；骑手认领配送单须使用带状态条件的单条原子 `UPDATE`（校验受影响行数 `== 1`），多表写入必须加 `@Transactional`。
- **英文种子与静态兜底**：`db/seed.sql` 中的餐厅、分店、菜品、示例评价固定使用英文，时间字段统一基于 `NOW() - INTERVAL ...` 生成，预置全分店覆盖订单以保证除法查询结果非空；默认图片路径指向前端静态资源，确保未启动 MinIO 时只读浏览与 SQL 查询仍可正常运行。

### 3. 登录鉴权与 SSE 实时推送规范
- **快照 + 增量流模式**：各实时页面挂载时先调一次 REST `GET` 获取完整初始快照，再建立原生 `new EventSource('/api/...')` 监听增量事件；断线重连触发时重新拉取一次快照兜底。
- **事务提交后推送**：服务端所有 SSE 消息必须在数据库事务成功提交之后触发（使用 `@TransactionalEventListener(phase = AFTER_COMMIT)`），禁止在未提交事务内提前推送状态。

### 4. 多语言与双语文档规范
- **前端界面双语**：导航、按钮、表头、状态枚举、九类 SQL 题型说明全部接入前端轻量中英字典，顶栏提供 `EN | 中文` 切换开关，**默认语言锁定为 `EN`**。
- **仓库双语文档单源同步**：根目录 `README.md` / `README.zh-CN.md` 与 `docs/PROJECT_SPEC.md` / `docs/PROJECT_SPEC.zh-CN.md` 同时保留中英双版本。日常开发调整以中文版（`*.zh-CN.md`）为唯一修改源，合并主分支或封版前单向同步至英文版，禁止两边各自独立手改；课程提交的 `Report` 与 `PPT` 仅维护英文版。

### 5. Git 协作规范
- **提交与评审语言**：`git commit` 提交信息统一使用**英文 Conventional Commits**（如 `feat(menu): add dish CRUD with MinIO upload`、`fix(courier): guard atomic delivery claim`），严禁附加 AI 署名；GitHub Issue、PR 描述与代码评审讨论统一使用**中文**。
- **并行节奏**：第 0 天冻结 `schema.sql`、`seed.sql`、路由占位文件及 `AuthService` / `OrderStateService` / `StorageService` / `SseHub` 接口签名后切分支并行开发；合并前须在本地跑通 `init-db` 与对应链路自测。
