# QuickBite 外卖点餐平台 · 项目方案与开发规范

[English](./PROJECT_SPEC.md) | **简体中文** · [返回仓库首页](../README.zh-CN.md)

---

## 一、核心链路图

![QuickBite 核心业务链路与四人垂直分工](./assets/core-workflow.zh-CN.png)

---

## 二、需求边界与已决事项（Scope & Non-goals）

### 1. 四端核心业务范围
- **顾客端**：注册登录、个人资料与收货地址簿完整 CRUD（含物理删除）→ 首页搜店/搜菜 → 进入具体分店独立加购 → 订单确认页核对清单、选定地址与支付方式并锁单（`PENDING_PAYMENT`）→ 独立收银台页完成支付（`PAID`）或在订单列表继续支付/取消未付订单（`CANCELLED`）→ SSE 实时进度条与 SVG 骑手小地图跟踪 → 送达后提交星级短评与多张晒图。
- **商家端**：维护本店菜单分类层级与菜品信息（新增、查询、修改、上传菜品图至 MinIO、上下架 `is_available` 与软删除 `deleted_at`）→ SSE 实时接收已支付新单、接单备餐（`PREPARING`）与标记出餐（`READY`，同步创建待抢配送单）。
- **骑手端**：SSE 实时监听待抢配送池 → 单条条件 SQL 原子抢单（`WAITING → ASSIGNED`）→ 到店取餐（`PICKED_UP`，联动订单进入 `DELIVERING`）→ 确认送达（`DELIVERED`）。
- **统计分析端**：基于 15 张关系表实时执行并展示课程要求的 9 大类复杂 SQL 查询（单表、内/外/自连接、`GROUP BY + ORDER BY` 聚合、日期时间函数、嵌套子查询、相关子查询、`UNION / INTERSECT / EXCEPT` 集合运算、多表连接、除法查询）。

### 2. 关键业务与数据建模已决事项（Closed Decisions）
- **分店隔离购物车**：`cart_item` 绑定 `(user_id, branch_id, item_id)`，顾客进入某分店仅展示、增减和结算该分店的购物车商品，不存在跨分店混点或合单。
- **锁单与支付两步独立事务**：订单确认页提交锁单（写 `orders[PENDING_PAYMENT]` + `order_item` + `payment[PENDING]` + 清空当前分店购物车）与收银台确认支付（更新 `payment[PAID]` + 推进 `orders[PAID]`）拆为两步事务，完整体现交易与支付状态生命周期。
- **订单快照与物理/软删除分工**：`orders` 表冗余快照下单时的收件人、电话与完整收货地址文本，`order_item` 表冗余快照下单瞬间的菜名与单价；因此个人中心 `customer_address` 可执行真实物理 `DELETE`（满足课程 10 分实体完整 CRUD 要求且不篡改历史订单），而商家 `menu_item` 仅做上下架与软删除（保护历史订单菜品关联）。
- **评论与多媒体存储边界**：不引入 MongoDB 等额外文档库；评价星级与文字短评直接存 MySQL `review` 表以保障本地 ACID 事务与复杂 SQL 关联分析；一评多图拆出 `review_image` 子表（`review 1:N review_image`，存排序号与路径元信息）严格满足第一范式（1NF），图片二进制统一存 MinIO，服务端保持无状态且不做本地磁盘存储降级。

### 3. 第一版明确不做清单（Non-goals）
- **不做已支付订单的退单与退款仲裁**：仅支持取消 `PENDING_PAYMENT` 未支付订单，支付成功后不设中途退单、商家拒单或原路退款流程。
- **不做平台管理总后台与门店增删页**：餐厅品牌、分店、店员及骑手账号绑定由种子数据预置，网页端商家后台聚焦菜单分类与菜品管理。
- **不做跨店合单、营销计价与外部商业 SDK**：不做跨分店拆单结算、优惠券满减、动态阶梯配送费；不对接真实第三方支付网关与商用 GPS 地图 SDK（采用站内收银台模拟扣款与 SVG 路线插值地图）。
- **不堆叠重型架构样板**：不引入战术级 DDD 分层、不引入隐藏 SQL 的重型 ORM（JPA / Hibernate）。

---

## 三、选定的技术栈

| 层级 | 选型 | 用途与约定 |
|---|---|---|
| **前端** | Vue 3 + Vue Router 4 + Tailwind CSS 4 + 原生 CSS/JS | 单页应用，保留自定义样式与原生表单校验；内置轻量 `EN \| 中文` 界面文案切换（**默认 `EN`**） |
| **后端** | Java 21 + Spring Boot 3.5（Spring Web + `JdbcClient` + Flyway） | `JdbcClient` 显式编写原生 SQL 映射 Java `record`；Flyway 自动管理三段式 DDL 与种子版本迁移 |
| **登录鉴权** | `BCrypt` + Spring `HttpSession`（`HttpOnly; SameSite=Lax` Cookie） | 同源代理下普通 `fetch` 请求与浏览器原生 `EventSource` 自动携带登录会话 |
| **事件与实时推送** | Spring `ApplicationEvent` + `SseEmitter` + 原生 `EventSource` | 业务事务内发布领域事件，`@TransactionalEventListener(AFTER_COMMIT)` 监听后经 SSE 推送三端 |
| **关系数据库** | MySQL 8.4 LTS（Docker 镜像 `mysql:8.4`，`InnoDB`，`utf8mb4`） | 存储 15 张规范化业务关系表、短评文本与多媒体路径元信息；原生支持 `INTERSECT` / `EXCEPT` |
| **对象存储** | MinIO（Docker 镜像 `minio/minio` + `minio/mc` 自动建桶） | 无状态存储商家上传的菜品图片与顾客多张评价晒图（兼容 S3 协议） |
| **建模与编排** | PowerDesigner / ERwin + Docker Compose | 正向产出 LDM / PDM 与三段式 MySQL DDL；一键拉起 `mysql:8.4` 与 `minio` 容器 |

---

## 四、四人分工表

| 成员 | 负责业务链路 | 独占前端路由 | 独占后端模块与写主表 | 建模与课程交付物 |
|---|---|---|---|---|
| **成员 1**<br>账号与菜单后台 | 注册登录与会话鉴权 → 个人资料与收货地址簿完整 CRUD（物理删除）→ 商家分类与菜品管理（MinIO 传图、上下架与软删除） | `/login`<br>`/profile`<br>`/merchant/menu` | **模块**：`AuthController`、`AddressController`、`CatalogController`、`MerchantMenuController`、`AuthService`、`StorageService`<br>**写主表（7 张）**：`app_user`、`customer_address`、`restaurant`、`branch`、`staff`、`menu_category`、`menu_item` | • 用户管理（10 分）与实体完整 CRUD（10 分）实现<br>• 英文 Report Part 1（需求分析与角色用例，10 分） |
| **成员 2**<br>点餐与收银结算 | 首页搜店/搜菜 → 分店选菜与底部购物车抽屉 → 订单确认页锁单快照（`PENDING_PAYMENT`）→ 独立收银台页支付（`PAID`）→ 订单列表（含继续支付/未付取消） | `/`<br>`/branches/:id`<br>`/checkout`<br>`/pay/:orderId`<br>`/orders` | **模块**：`CartController`、`OrderController`、`PaymentController`、`OrderStateService`<br>**写主表（4 张）**：`cart_item`（含 `branch_id`）、`orders`、`order_item`、`payment` | • 锁单快照（地址/菜名/单价）与独立收银支付两步事务控制<br>• 英文 Report 系统架构与交易事务设计章节 |
| **成员 3**<br>履约 SSE 跟踪与评价 | 商家实时接单出餐 → 骑手实时原子抢单取送 → 顾客 SSE 进度条与骑手小地图 → 送达同页多图评价（图片存 MinIO） | `/merchant/orders`<br>`/courier`<br>`/orders/:id` | **模块**：`MerchantOrderController`、`CourierController`、`ReviewController`、`SseNotificationListener`、`SseHub`<br>**写主表（4 张）**：`courier`、`delivery`、`review`、`review_image` | • 三端实时联动演示（10 分）与并发原子抢单校验<br>• 英文 Report 界面体验章节 + 英文汇报 PPT（10 分） |
| **成员 4**<br>正向建模与九类 SQL | LDM → 3NF → PDM 正向数据库建模 → Flyway 三段式 MySQL DDL 与英文种子脚本 → 九类复杂 SQL 实时分析页 | `/stats` | **模块**：`StatsController`<br>**表权限**：只读查询全部 15 张表（不写业务表），担任 Flyway 迁移脚本、`schema.sql` 与 `seed.sql` 唯一维护人 | • LDM + 3NF + PDM（30 分）<br>• 三段式 DDL + 九类 SQL 查询结果（30 分）<br>• 英文 Report Part 2 & 3 撰写与全文统稿 |

*注：小组组长负责在截止前统一核验英文报告（含答题纸封面全员签名附件）、代码与英文 PPT，按 `TeamName_AssignmentName.zip` 命名提交。*

---

## 五、开发规范

### 1. 模块写入边界与事件解耦
- **单页单主、单表单主**：每人仅修改自己名下的 `View.vue` 与 `Controller`，仅对自己名下的数据表执行 `INSERT / UPDATE / DELETE`；跨模块查询使用只读 `JOIN`。
- **状态流转与 SSE 推送解耦**：订单主状态流转（`PENDING_PAYMENT → PAID → PREPARING → READY → DELIVERING → DELIVERED` 及 `PENDING_PAYMENT → CANCELLED`）统一经 `OrderStateService` 执行，禁止外部手写 `UPDATE orders SET status = ...`。`OrderStateService` 与骑手抢单逻辑对 `SseHub` **零依赖**，仅在事务内通过 Spring `ApplicationEventPublisher` 发布纯内存领域事件（如 `OrderLifecycleEvent`）；通知模块通过 `@TransactionalEventListener(phase = AFTER_COMMIT)` 监听提交后事件再调用 `SseHub` 广播。
- **关系库与无状态对象存储边界**：菜品图片与评价晒图统一经 `POST /api/files` 写入 MinIO Bucket，MySQL 表（`menu_item.image_url`、`review_image.image_url`）仅保存对象访问路径元信息，严禁使用 `BLOB` 或写入服务端本地磁盘目录。

### 2. 正向数据库建模、Flyway 与原生 SQL 规范
- **正向建模与三段式 DDL**：严格遵循 `需求边界 → LDM（≥10 实体，显式包含 1:1、1:N、N:1、自关联与逻辑 M:N 及基数）→ 3NF 规范化 → PDM → MySQL DDL` 顺序。Flyway 迁移脚本按评分标准拆分为 `V1__create_tables.sql`（纯建表）、`V2__add_constraints.sql`（`ALTER TABLE` 添加主外键与 `UNIQUE` / `CHECK` 约束，添加主键后再声明 `AUTO_INCREMENT`）、`V3__create_indexes.sql`（`CREATE INDEX`）、`V4__seed_data.sql`，同时导出合并版 `db/schema.sql` 供课程报告核对。
- **显式原生 SQL 与事务约束**：业务读写与 `/stats` 九类查询均使用 `JdbcClient` 可读原生 SQL；骑手认领配送单须使用带状态条件的单条原子 `UPDATE ... WHERE courier_id IS NULL AND status = 'WAITING'`（校验受影响行数 `== 1`），多表写入必须加 `@Transactional`。
- **全英文种子数据**：种子数据中的餐厅、分店、分类、菜品与示例评价统一使用英文，时间字段基于 `NOW() - INTERVAL ...` 动态生成，并预置覆盖全部分店的订单样本以保证除法查询结果非空。

### 3. 统一 REST 契约与 SSE 实时流规范
- **统一响应信封**：所有 REST JSON 接口统一返回 `{ "code": 0, "message": "ok", "data": ... }`；参数校验与业务冲突由 `@RestControllerAdvice` 全局拦截并返回对应 HTTP 状态码（`400/401/403/404/409/500`）及非 `0` 错误码信封。
- **快照 + 提交后增量流**：各实时页面挂载时先调一次 REST `GET` 获取完整初始快照，再建立原生 `new EventSource('/api/...')` 监听增量事件；断线重连触发时重新拉取一次快照兜底。

### 4. 多语言与双语文档规范
- **前端界面双语**：导航、按钮、表头、状态枚举、九类 SQL 题型说明全部接入前端轻量中英字典，顶栏提供 `EN | 中文` 切换开关，**默认语言锁定为 `EN`**。
- **仓库双语文档单源同步**：根目录 `README.md` / `README.zh-CN.md` 与 `docs/PROJECT_SPEC.md` / `docs/PROJECT_SPEC.zh-CN.md` 同时保留中英双版本。日常开发调整以中文版（`*.zh-CN.md`）为唯一修改源，合并主分支或封版前单向同步至英文版，禁止两边各自独立手改；课程提交的 `Report` 与 `PPT` 仅维护英文版。

### 5. Git 协作与开发推进顺序
- **开发推进顺序**：按 `1. 需求边界定稿 → 2. LDM/3NF/PDM 正向建模 → 3. Flyway 三段式 DDL 与种子脚本 → 4. API/领域事件契约与 Walking Skeleton 最小运行底座合入 main → 5. 四人按纵向切片拉 feat/<module> 分支并行开发并提 PR` 推进。
- **提交与评审语言**：`git commit` 提交信息统一使用**英文 Conventional Commits**（如 `feat(menu): add dish management with MinIO upload`、`fix(courier): guard atomic delivery claim`），严禁附加 AI 署名；GitHub Issue、PR 描述与代码评审讨论统一使用**中文**。
