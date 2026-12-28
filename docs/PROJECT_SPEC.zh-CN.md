# QuickBite 外卖点餐平台 · 项目方案与开发规范

[English](./PROJECT_SPEC.md) | **简体中文** · [返回仓库首页](../README.zh-CN.md)

---

## 一、核心链路图

![QuickBite 核心业务链路与四人分工](./assets/core-workflow.zh-CN.png)

---

## 二、需求边界与已决事项（Scope & Closed Decisions）

### 1. 四端核心业务范围
- **顾客端**：自助注册与登录、个人资料与收货地址簿完整 CRUD（含收货人姓名/电话及物理删除）→ 首页按城市/关键词搜店搜菜 → 进入门店独立加购 → 订单确认页核对清单、选定地址、填写备注并锁单（`PENDING_PAYMENT`）→ 独立收银台页选定支付方式完成付款（`PAID`），或在订单列表继续付款/取消未付订单（`CANCELLED`）→ SSE 实时进度条与 SVG 模拟配送路线 → 送达后提交星级文字评价与多张晒图。
- **商家端**：自助注册即同步创建首家门店并自动绑定管辖权（登录后也支持新增管理多家门店，通过 `?storeId=` 切换当前门店）→ 维护本店两级菜单分类与菜品（新增、查询、修改、上传菜品图至 MinIO、上下架 `is_available` 与物理删除）→ SSE 实时接收本店已付款新单、接单备餐（`PREPARING`）与标记出餐（`READY`，同事务创建待抢配送记录）→ 查看本店经营数据看板（前端不裸露任何 SQL 语句，以真实经营指标承接 9 大类复杂 SQL 查询）。
- **骑手端**：自助注册时填写初始车型（`vehicle_type`），登录后在工作台支持随时更换车型与切换“听单中 / 休息中”状态（`is_available`：休息时禁止抢单，手头有未送达在途单时禁止收工）→ SSE 实时监听待抢配送池 → 单条条件 SQL 原子抢单（写入 `courier_id` 与 `assigned_at`）→ 到店取餐（写入 `picked_up_at`，同事务推进订单至 `DELIVERING`）→ 确认送达（写入 `delivered_at`，同事务推进订单至 `DELIVERED`）。
- **商家经营数据看板**：面向门店经营视角（按已授权 `storeId` 隔离数据），通过真实商业分析卡片（营收排行、近 30 天单量趋势与平均配送分钟数、滞销菜与分类溢价菜诊断、下单与评价客群交/并/差集分析、买遍本店所有非空菜单分类的全满贯老客榜单）底层覆盖课程要求的全部 9 大类复杂 SQL 查询。

### 2. 关键业务与数据建模已决事项（Closed Decisions）
- **单层实体门店与多店 `M:N` 授权**：不拆分无实际品牌级业务的“品牌 + 分店”双层空壳，统一合并为 `store`（单行对应一家实际营业的外卖门店），通过 `merchant_store(user_id, store_id)` 复合主键表管理商家与门店的 `M:N` 授权。三类角色均开放自助注册与补绑：新账号写 `app_user + user_role`；新增 `COURIER` 角色同事务确保 `courier` 档案存在；新增 `MERCHANT` 角色同事务创建门店与 `merchant_store` 授权。已有手机号密码一致时向同一 `app_user` 行补绑新角色（已有该角色则幂等处理），密码错误返回 `401`。所有商家端 REST 与 SSE 接口均通过显式路径 `/api/merchant/stores/{storeId}/...` 校验授权，不在 `HttpSession` 中保存可变的“当前门店”状态。
- **手机号唯一身份与可选邮箱**：`app_user.phone` 必填且唯一，作为登录标识；`app_user.email` 允许为 `NULL` 且不再作为登录标识。
- **多值角色规范化（`V7`）**：角色关系唯一存放在 `user_role(user_id, role)`（复合主键、`user_id` 级联外键、三值 `CHECK`）；`app_user.role` 回填后删除。`app_user` 对 `user_role` 为 `1 : N`（V1 基线 13 张表在 V7 后为 14 张）。`LoginRequest` 必填 `{phone, password, role}` 并校验角色归属；单次会话绑定一个当前角色（`SessionUser(userId, role)` 与 `AuthUser.role` 保持单值，表示当前会话激活角色）。
- **门店菜单归属与无冗余购物车**：`menu_category` 直接挂载于 `store_id`（支持 `parent_id` 父子分类自关联），每道 `menu_item` 经分类唯一归属一家门店；因此 `cart_item` 使用 `cart_item_id` 代理主键，保存 `(user_id, item_id, quantity)` 与创建/更新时间，但不冗余 `store_id`（彻底消除菜品与门店错配隐患），进入某门店时通过关联查询仅展示与结算该门店的购物车项。
- **两步锁单收银与单套订单状态机**：不拆独立的伪 `1:1` 支付空壳表，`payment_method` 与 `paid_at` 直接内嵌于 `orders` 表（共 14 列）。确认页锁单（写 `orders[PENDING_PAYMENT]` + `order_item` + 清空当前门店购物车）与收银台付款（条件更新 `orders` 为 `PAID` 并写入 `payment_method`、`paid_at`）分两步独立事务执行。同理，`courier` 共用 `user_id` 为主键，`delivery` 与 `review` 均共用 `order_id` 为主键；`delivery` 表仅在商家标记 `READY` 出餐时创建，不维护第二套重复的 `delivery.status` 枚举，仅以 `courier_id` 及 `assigned_at / picked_up_at / delivered_at` 时间戳配合 `orders.status` 表达履约进度。
- **历史快照自保与零软删除表**：`orders` 冗余快照下单瞬间的收货人、电话与完整收货地址文本，`order_item` 冗余快照成交瞬间的菜名与单价（不存可计算的 `line_total`），且 `orders.address_id` 与 `order_item.item_id` 均设为可空并配置 `ON DELETE SET NULL`。全库不设任何 `deleted_at` 软删除列：菜品日常停售走 `is_available` 开关，删除建错菜品与删除顾客地址簿均执行真实物理 `DELETE`（老订单靠快照完整展示，非空分类由 `RESTRICT` 外键拦截保护）。
- **评价严格 3NF、多媒体边界与物理类型标尺**：`review` 仅绑定 `order_id` 主键，不冗余可经订单推导的 `user_id / store_id`；一评多图拆出 `review_image` 子表（`review 1:N review_image`）满足 1NF，图片二进制统一存无状态 MinIO。全库金额统一用 `DECIMAL(10,2)`，时间统一用 `DATETIME`，固定状态与车型统一采用 `VARCHAR(32) + CHECK (...)` 约束（禁用 MySQL `ENUM`）。
- **单店视角看板与前端零裸露 SQL**：Web 页面严禁展示任何裸露 SQL 语句或课程题型编号；集合运算（本店下单客群与评价客群的 `UNION / INTERSECT / EXCEPT`）与除法查询（买遍本店全部非空分类的老客）均收敛在单家门店内部，既符合商家数据隐私边界，又保证现场新注册空门店不会导致既有门店的除法查询结果变空。

### 3. 第一版明确不做清单（Non-goals）
- **不做已支付订单的退单、多次支付流水与退款仲裁**：仅支持取消 `PENDING_PAYMENT` 未支付订单，支付成功后不设中途退单、商家拒单或原路退款。
- **不做平台管理员审批后台**：商家自助注册建店直接生效，不设平台人工资质审核、封号与抽佣结算后台。
- **不做跨店合单、营销计价与外部商业 SDK**：不做跨门店合并结算、优惠券满减、动态配送费；不对接真实第三方支付网关。配送地图由前端 SVG 模拟小地图实现，不接入真实地图 SDK、地理编码或实时 GPS。
- **不堆叠重型架构样板**：不引入战术级 DDD 分层、不引入隐藏 SQL 的重型 ORM（JPA / Hibernate）。

---

## 三、选定的技术栈

| 层级 | 选型 | 用途与约定 |
|---|---|---|
| **前端** | Vue 3 + TypeScript + Vue Router 4.6 + TanStack Vue Query 5 + Vercel UI SDK（`@ui-sdk/vue`）+ Tailwind CSS 4 + 原生 CSS | 单页应用，UI SDK 提供交互控件，保留原生表单校验；内置轻量 `EN \| 中文` 界面文案切换（**默认 `EN`**） |
| **后端** | Java 21 + Spring Boot 3.5（Spring Web + `JdbcClient` + Flyway） | `JdbcClient` 显式编写原生 SQL 映射 Java `record`；Flyway 自动管理三段式 DDL 与种子版本迁移 |
| **登录鉴权** | `BCrypt` + Spring `HttpSession`（`HttpOnly; SameSite=Lax` Cookie） | 同源代理下普通 `fetch` 请求与浏览器原生 `EventSource` 自动携带登录会话 |
| **事件与实时推送** | Spring `ApplicationEvent` + `SseEmitter` + 原生 `EventSource` | 业务事务内发布领域事件，`@TransactionalEventListener(AFTER_COMMIT)` 提交后向订单与配送页面推送信号 |
| **关系数据库** | MySQL 8.4 LTS（Docker 镜像 `mysql:8.4`，`InnoDB`，`utf8mb4`） | 存储 13 张 3NF 规范化业务关系表、`VARCHAR(32) + CHECK` 约束与多媒体路径；原生支持 `INTERSECT` / `EXCEPT` |
| **对象存储** | MinIO（Docker 镜像 `cgr.dev/chainguard/minio`；后端首次上传时自动创建配置的桶） | 无状态存储商家上传的菜品图片与顾客多张评价晒图（兼容 S3 协议） |
| **建模与编排** | Navicat Data Modeler + Docker Compose | 正向产出 LDM / PDM 图与三段式 MySQL DDL；一键拉起 `mysql:8.4` 与 `minio` 容器 |

---

## 四、13 张核心表与四人分工表

### 1. 13 张规范化业务表总览
- **账号、门店与菜单域（V7 后 7 张；V1 基线为 6 张）**：`app_user`、`user_role`（V7 新增）、`customer_address`、`store`、`merchant_store`、`menu_category`、`menu_item`
- **购物车与订单结算域（3 张）**：`cart_item`、`orders`（内嵌收货快照与 `payment_method / paid_at`）、`order_item`（内嵌菜名与成交单价快照）
- **配送履约与评价晒图域（4 张）**：`courier`（共享 `user_id` 主键）、`delivery`（共享 `order_id` 主键）、`review`（共享 `order_id` 主键）、`review_image`

### 2. 四人分工表（单页单主 + 按业务事务阶段单主）

| 成员 | 负责业务链路与事务阶段 | 独占前端路由 | 后端模块与主责写入范围 | 建模与课程交付物 |
|---|---|---|---|---|
| **成员 1**<br>认证、门店与菜单后台 | 三角色注册（含商家注册建首店、骑手注册建档）与登录鉴权 → 个人资料与地址簿完整物理 CRUD → 商家新增门店、分类树与菜品管理（MinIO 传图、上下架与物理删除） | `/login`<br>`/profile`<br>`/merchant/menu` | **模块**：`AuthController`、`AddressController`、`CatalogController`、`MerchantStoreController`、`MerchantMenuController`、`AuthService`、`StorageService`<br>**主责写表（6 张 + 骑手注册初始化）**：`app_user`、`customer_address`、`store`、`merchant_store`、`menu_category`、`menu_item`（骑手注册同事务初始化 `courier`） | • 用户管理（10 分）与实体完整 CRUD（10 分）实现<br>• 英文 Report Part 1（需求分析与角色用例，10 分） |
| **成员 2**<br>搜店点餐与两步收银 | 首页搜店搜菜 → 门店菜单浏览与本店购物车抽屉 → 确认页锁单快照（`PENDING_PAYMENT`）→ 独立收银台付款（`PAID`）→ 订单列表（继续付款 / 未付取消 `CANCELLED`） | `/`<br>`/stores/:id`<br>`/checkout`<br>`/pay/:orderId`<br>`/orders` | **模块**：`CartController`、`OrderController`<br>**主责写表（3 张 · 管 `PAID` 及之前订单事务）**：`cart_item`、`orders`（创建、`PAID`、`CANCELLED`）、`order_item` | • 锁单快照（地址/菜名/单价）与独立收银两步事务控制<br>• 英文 Report 系统架构与交易事务设计章节 |
| **成员 3**<br>实时履约 SSE 与评价 | 商家实时接单备餐与出餐建配送单 → 骑手改车型/切开工开关与原子抢单取送 → 顾客 SSE 进度条与 SVG 模拟配送路线 → 送达后多图评价（图片存 MinIO） | `/merchant/orders`<br>`/courier`<br>`/orders/:id` | **模块**：`MerchantOrderController`、`CourierController`、`OrderTrackingController`、`ReviewController`、`SseNotificationListener`、`SseHub`<br>**主责写表（4 张 + `PAID` 之后订单履约状态）**：`courier`、`delivery`、`review`、`review_image`，并在接单/出餐/取送事务内条件推进 `orders.status` | • 三端实时联动演示（10 分）与并发原子抢单校验<br>• 英文 Report 界面体验章节 + 英文汇报 PPT（10 分） |
| **成员 4**<br>正向建模与经营看板 | Navicat LDM → 3NF → PDM 正向数据库建模 → Flyway 三段式 MySQL DDL 与英文种子脚本 → 商家端经营数据看板（无裸露 SQL 承载九类复杂查询） | `/merchant/analytics` | **模块**：`MerchantAnalyticsController`<br>**表权限**：只读查询全部 13 张表（按授权 `storeId` 过滤，不写业务表），担任 Flyway 迁移脚本（`V1-V5`）唯一维护人 | • LDM + 3NF 关系模式 + PDM（30 分）<br>• 三段式 DDL + 九类 SQL 查询结果（30 分）<br>• 英文 Report Part 2 & 3 撰写与全文统稿 |

*注：小组组长负责在截止前统一核验英文报告（含答题纸封面全员签名附件）、代码与英文 PPT，按 `TeamName_AssignmentName.zip` 命名提交。*

---

## 五、开发规范

### 1. 事务阶段边界、显式门店鉴权与事件解耦
- **单页单主、按事务阶段写表**：每人仅修改自己名下的 `View.vue` 与 `Controller`。跨表原子业务（如骑手注册写 `app_user + courier`、商家出餐改 `orders` 并插 `delivery`、骑手取送餐改 `delivery` 并推进 `orders`）由对应阶段负责人在同一个 `@Transactional` 本地事务内直接带前置状态条件完成，避免为死守物理单表教条而造跨模块回调；`orders` 状态在 `PAID` 及之前归成员 2 推进，`PAID` 之后（`PREPARING → READY → DELIVERING → DELIVERED`）归成员 3 推进。
- **无会话状态的显式门店鉴权**：所有商家端菜单、订单、看板与 SSE 接口统一携带 `/api/merchant/stores/{storeId}/...`，均须调用 `AuthService.requireMerchantStore(userId, storeId)` 校验 `merchant_store` 授权记录，且写操作 SQL 同时附带 `AND store_id = :storeId` 条件兜底。
- **业务事务与 SSE 推送解耦**：订单与配送事务模块对 `SseHub` **零依赖**，仅在事务内通过 Spring `ApplicationEventPublisher` 发布领域事件（携带 `orderId`、`storeId`、`status`）；通知模块通过 `@TransactionalEventListener(phase = AFTER_COMMIT)` 在事务提交后经 `SseHub` 广播刷新信号。
- **关系库与无状态对象存储边界**：菜品图片与评价晒图统一经 `POST /api/files` 写入 MinIO Bucket，MySQL 表（`menu_item.image_url`、`review_image.image_url`）仅保存对象访问路径元信息，严禁存 `BLOB` 或写入服务端本地磁盘目录。

### 2. 正向数据库建模、Flyway 与按真实 SQL 建索引规范
- **正向建模与三段式 DDL**：严格遵循 `需求边界 → Navicat LDM（13 实体，显式呈现 1:1、1:N、N:1、自关联与逻辑 M:N 及基数）→ 3NF 关系模式校验 → MySQL 8.4 PDM → 三段式 DDL` 顺序。Flyway 迁移脚本按课程评分标准拆为：
  - `V1__create_tables.sql`：纯 `CREATE TABLE` 字段与物理类型定义；
  - `V2__add_constraints.sql`：`ALTER TABLE` 添加主键（添加主键后再声明自增列的 `AUTO_INCREMENT`）、外键（`RESTRICT / CASCADE / SET NULL`）、`UNIQUE` 与 `VARCHAR(32)` 状态/数值 `CHECK` 约束；
  - `V3__create_indexes.sql`：对照已落地的四端接口与经营看板真实 SQL 中的 `WHERE / JOIN / ORDER BY` 条件建立组合索引，并通过 `EXPLAIN ANALYZE` 实测确认命中，严禁脱离查询拍脑袋堆砌冗余索引或重复给主键/`UNIQUE` 首列建索引；
  - `V4__seed_data.sql`：唯一 seed 来源，包含全英文动态时间演示数据。
- **显式原生 SQL 与并发条件更新**：业务读写与经营看板查询均使用 `JdbcClient` 可读原生 SQL；搜店搜菜使用 `EXISTS` 半连接避免多表 `LEFT JOIN + DISTINCT` 行数膨胀；列表查询先分页取主单再用 `WHERE order_id IN (...)` 批量取明细；骑手抢单须使用单条原子 `UPDATE delivery SET courier_id = :uid, assigned_at = NOW() WHERE order_id = :oid AND courier_id IS NULL`（校验受影响行数 `== 1`，冲突返回 `409`）。
- **全英文动态时间种子数据**：种子数据中的门店、分类、菜品与评价统一使用英文，时间字段基于 `NOW() - INTERVAL ...` 动态生成，预置同一商家管理多家门店及覆盖单店全部非空菜单分类的顾客订单样本，保证单店除法查询与集合运算结果稳定非空。

### 3. 统一 REST 契约与 SSE 实时流规范
- **统一响应信封**：所有 REST JSON 接口统一返回 `{ "code": 0, "message": "ok", "data": ... }`；参数校验与业务冲突由 `@RestControllerAdvice` 全局拦截并返回对应 HTTP 状态码（`400/401/403/404/409/500`）及非 `0` 错误码信封。
- **快照 + 提交后增量流**：SSE 仅用于订单与配送实时页面（菜单与经营看板按请求拉取）；实时页面挂载时先调 REST `GET` 获取快照，再建 `new EventSource(...)` 监听提交后事件；商家切换 `?storeId=` 时须先关闭旧 `EventSource` 再重拉目标门店快照。

### 4. 多语言与双语文档规范
- **前端界面双语**：导航、按钮、表头、状态徽章与经营看板指标标题接入前端轻量中英字典，顶栏保留 `EN | 中文` 切换开关，**默认语言锁定为 `EN`**；Web 界面严禁展示裸露 SQL 代码。
- **仓库双语文档单源同步**：根目录 `README.md` / `README.zh-CN.md` 与 `docs/PROJECT_SPEC.md` / `docs/PROJECT_SPEC.zh-CN.md` 同时保留中英双版本。日常调整以中文版（`*.zh-CN.md`）为唯一修改源，合并主分支或封版前单向同步至英文版，禁止两边各自独立手改；课程提交的 `Report`（含 SQL 语句及数据库客户端执行结果截图）与 `PPT` 仅维护英文版。

### 5. Git 协作与开发推进顺序
- **开发推进顺序**：按 `1. 需求边界与 13 表模型定稿 → 2. Navicat LDM/3NF/PDM 正向建模 → 3. Flyway V1/V2 建表约束与英文种子脚本 → 4. API/领域事件契约与 Walking Skeleton 合入 main → 5. 四人按纵向切片拉 feat/<module> 分支并行开发、补齐 V3 实测索引并提 PR` 推进。
- **提交与评审语言**：`git commit` 提交信息统一使用**英文 Conventional Commits**（如 `feat(store): support merchant self-registration with initial store`、`fix(courier): guard atomic delivery claim`），严禁附加 AI 署名；GitHub Issue、PR 描述与代码评审讨论统一使用**中文**。

### 6. 代码与测试注释规范
- **类与字段注释**：所有领域枚举、record、事件和公共类必须使用中文 Javadoc 说明“这个类是什么”以及对应的领域概念或数据表；record 字段或普通字段通过 `@param` 或字段注释写明含义。
- **枚举常量说明**：每个枚举常量单独说明其业务语义和所处阶段，不得只在枚举类型上写总述。
- **约束与时间语义**：字段注释需写明合法取值或范围、是否可空、可空字段何时为 `null`，以及时间字段的时间基准；领域事件时间统一说明为 UTC `Instant`。
- **测试文件顶部说明**：每个测试文件必须在 `package` 声明之前用块注释写明三部分：`测试数据`（固定输入、ID、时间、枚举和空值样例）、`期望结果`（数量、字段值、可空性和事件形状）、`测试过程`（从准备输入到断言的简短步骤，以及是否依赖 Spring 上下文或数据库）。
- **测试类与方法注释**：测试类用 Javadoc 概括测试目标，每个 `@Test` 方法用一句话说明要验证的契约；不写复述代码的逐行注释。
- **一致性与边界**：字段、枚举、测试数据或契约变化时必须同步更新注释；注释不得包含凭据、个人敏感信息或 AI 生成署名，只解释意图、约束与非显然原因。

### 7. 模块目录边界、OpenAPI 分片合并与工程门禁（Closed Decisions）
- **细粒度业务模块与 `internal` 封装**：后端划分为纯技术底座 `com.quickbite.platform.{api,session,persistence,sse,storage}` 与 11 个单概念业务模块 `com.quickbite.modules.{auth,address,store,menu,media,cart,order,courier,delivery,review,analytics}`（未动工模块不预建空目录）。模块根包仅暴露跨模块最小公开契约（如 `OrderStatus`、`OrderStatusChangedEvent`、`VehicleType`、`DeliveryPoolAction`、`DeliveryPoolChangedEvent`），内部实现统一收进 `modules.<module>.internal`，由 ArchUnit（`ModuleArchitectureTest`）机械守护无环依赖、`internal` 封装与 13 张表写操作归属独占。前端对齐同名分层 `frontend/src/{app,shell,pages,features,shared}`，`features/*` 之间严禁横向互引（由 `oxlint` `no-restricted-imports` 强制拦截），本模块内部使用相对路径导入，仅在 `pages/` 薄路由层组装；`oxlint` 同时禁止 `pages`/`shell` 反向依赖 `app`、`pages` 依赖 `shell` 及 `features` 导入 `vue-router`。
- **OpenAPI 概念分片、唯一合并产物与 Orval 客户端生成**：接口契约统一置于仓库根目录 `api/openapi/`。`api/openapi/spec/document.yaml` 维护顶层元数据与 `cookieAuth`；`api/openapi/spec/shared.yaml` 维护全局唯一的 `SuccessMeta`、`ErrorResponse`、公共响应、参数与跨模块枚举；各业务概念按 `<module>.yaml` 独立维护分片（如 `courier.yaml`、`delivery.yaml`、`review.yaml`，其余模块随契约定稿增补，不建空占位文件），通过 `scripts/bundle-openapi.sh` 确定性合并生成唯一发布契约 `api/openapi/openapi.yaml`，并由 Orval（`frontend/orval.config.ts`）自动生成前端 `fetch` 请求函数、TS 模型与 Zod 请求参数校验至 `frontend/src/shared/api/generated/`（`make openapi-check` 同时拦截合并产物与生成客户端漂移，禁止手工编辑生成文件）。
- **统一构建与快慢分层门禁**：根目录 `Makefile` 提供统一命令入口（`make setup-hooks`、`make check`、`make backend-it`）。本地 `pre-commit` 仅针对暂存改动执行增量快筛与 `commit-msg` 英文 Conventional Commits 校验；GitHub Actions CI 分设无容器快速门禁 `verify`（Gitleaks、Flyway 已合入迁移不可变检查、OpenAPI 零漂移与 Redocly 校验、后端 Spotless/Checkstyle/Error Prone/ArchUnit/单测、前端 `oxfmt`/`oxlint`/`vue-tsc`/Vitest/`vite build`）与真实 MySQL 8.4 集成门禁 `integration-test`（`QUICKBITE_IT=true`）。
- **前端基建库与 UI SDK 契约（Closed）**：使用锁定精确版本 `vue-router@4.6.5`、`@tanstack/vue-query@5.108.10` 与 `@ui-sdk/vue@0.1.0-beta.26` / `@ui-sdk/core@0.1.0-beta.26`（不装 shadcn，不混用其它组件库）。全局 CSS 依次导入 `@ui-sdk/core/layer.css`、`tailwindcss`、`@ui-sdk/core/web.css`（置于 `layer(components)`），再以 `:root` 覆盖 `--ui-*` 品牌变量并固定 `color-scheme: light`。实心/危险按钮写 `data-variant="solid"` / `data-variant="destructive"` 属性；异步按钮等待态使用 UI SDK Promise pending 单一通道。SDK 未提供的 Badge 与状态提示统一由 `shared/ui` 的 `QbBadge`、`QbState`（契约类型在 `shared/ui/types.ts`）和 `@layer components` 中的 `.qb-card`、`.qb-table` 提供；自定义样式不新增全局 `[data-slot]` 选择器。当前基础层在 `app` 组合根安装 `VueQueryPlugin` 并提供 `createAppQueryClient` 工厂（401/403/409 等 4xx 与 Mutation 不重试），不引入 Pinia。
- **查询缓存与传输解包契约（Closed）**：Orval 保持 `client: "fetch"` + `apiRequest`，生成函数与请求层继续返回完整 `{ code, message, data }` 信封类型；后续业务模块在各自 `features/<domain>/api.ts` 内解包 `res.data` 并把查询 `signal` 透传给生成函数的 `options`，`queries.ts` 持有包含业务作用域 ID（如 `storeId`）的层级 query key，`commands.ts` 在写成功后显式失效受影响 key（冲突 `409` 先重拉快照再提示）。缓存只存与语言无关的业务值，文案在渲染时按当前 locale 映射；门店级查询禁止跨 key 使用 `placeholderData`/`keepPreviousData`。可分享、可恢复的筛选状态放 URL query 并用 Zod 校验，弹窗开关与草稿留本地。i18n 的全局 `locale` 与通用词放 `shared/i18n`（默认 `en`，持久化偏好并同步 `<html lang>`），各 feature 在自身 `labels.ts` 维护本域双语字典。
- **快照与 SSE 纯基建契约（Closed）**：`shared/realtime` 提供无业务字段的快照-SSE 协调器（公开类型在 `types.ts`，实现于 `snapshot-sse.ts`），不持有业务列表数据，仅管理独立 `EventSource` 实例生命周期、`generation`、`dirty` 尾随合并、`AbortSignal` 取消与连接状态回调。首屏时序为先拉初始快照 S1、再建 SSE、收到 `connected` 后补偿拉取 S2（补偿期间有事件则补拉至干净）后才置 `ready=true`；调用方在 `ready=true` 前展示加载态以避免闪出旧 S1。后续断线重连保留 `ready=true` 与已有缓存数据并标记 `reconnecting`，补偿成功恢复 `open`；快照强制刷新须绕过缓存新鲜度（如 `staleTime: 0`）。`stop()`/`restart()` 必须关闭旧连接、取消未完成请求并递增 generation 丢弃旧回调。当前阶段范围仅含前端基建：不写业务页面，不实现登录/角色守卫或伪造鉴权接口；后续实时页面各自实例化该协调器并传入自身 URL 与 Vue Query 快照加载函数。
- **开发代理断流与停机超时（Closed）**：后端 `application.yml` 设置 `spring.lifecycle.timeout-per-shutdown-phase: 5s`，使正常 `SIGTERM` 在 Docker 默认 10s stop 强杀窗口前释放 SSE 长连接并退出；前端 `vite.config.ts` 在 `/api` 代理 `configure` 中监听上游 `proxyRes` 的 `error`/`aborted` 并关闭下游响应，避免 SSE 响应头已发出后上游崩溃导致浏览器收不到断流信号。该钩子只影响开发/预览代理，由 `src/tests/vite-proxy.test.ts` 做单元测试覆盖。
