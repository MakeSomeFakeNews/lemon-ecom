# 柠檬跨境ERP 开发文档

[在线演示](https://ecom.dqq.me) · 免安装体验电商看板、平台订单和利润报表，演示数据只读。

本文档介绍柠檬跨境ERP（Lemon Ecom ERP）的功能细节、架构设计与二次开发约定。项目由开源项目柠檬ERP 衍生，保留了其仓库、采购、财务、流程中心和系统平台能力，并新增了跨境电商模块。项目简介与快速开始见根目录 [README](../README.md)，各平台怎么接入、限制和需要真实账号核对的内容见 [platforms.md](platforms.md)，升级已有系统见 [upgrade.md](upgrade.md)。

| 端 | 技术栈 |
| --- | --- |
| 后端 | Java 17、Spring Boot 4.1、Spring Security + JWT、MyBatis-Plus 3.5、Redis、Flowable 8（工作流） |
| 前端 | Vite、Vue 3、Ant Design Vue 4、Vue Router 4、Pinia、Axios、ECharts 5 |
| 小程序 | uni-app（Vue 3），编译为微信小程序（`lemon-mp`，见「小程序」） |

## 功能

- **跨境电商**：平台店铺（平台、站点、结算币种、默认发货仓与平台仓、预估佣金率、补货周期与安全天数、渠道授权）、在线商品（平台 SKU 映射本地物料与多件装数量，Excel 导入）；平台订单（Excel 导入或渠道接口同步，按店铺 + SKU 匹配物料，批量出库生成销售出库、发货并回传平台、取消）、退货退款（仅退款 / 退货入库，冲减成本、重算利润）；头程货件（本地仓 → 平台仓的在途调拨，运费 / 关税分摊为单件头程成本，可接入审批）、平台仓库存（导入平台库存报告与系统库存比对）、补货建议（日均销量、可售天数、紧急 / 预警）、物流渠道（目的国 × 重量段费率、运费试算）；电商看板、平台结算（导入结算报告，费用回写订单，生成收款单核销店铺应收）、广告数据（ACOS、点击率、CPC）、利润分析（按店铺 / SKU / 国家、费用构成）；FBA 入库计划、报关资料与出口退税测算、货代询价；亚马逊结算与流量报告自动拉取、消息通知、多渠道配送、VAT 发票、透明计划、A+ 页面（见「跨境电商」）
- **供应链管理**：供应商（供货价格、默认供应商、物流公司标记）、客户（信用额度、账期、价格等级与执行价、关联供应商）、客户 / 供应商资料合并；采购订单（审核可接入审批流程、变更单、多币种、整单优惠、发票类型）→ 采购入库 / 退货（自动生成仓库单据、回写订单进度、生成应付，运费与订单优惠）；销售出库 / 退货直接开单（平台订单出库生成的单据也在这里查看）；进销存单据先存草稿再审核；商品速查；按再订货点的补货建议；进销存报表（销售、进货、经营状况、资产状况、商品分析、客户 RFM，代码在 ecom 模块）（见「供应链管理」）
- **财务管理**：会计科目、凭证（审核、记账）、期末结账（自动结转损益）；科目余额表、明细账、辅助核算、资产负债表、利润表、现金流量表（小企业会计准则格式，可追溯到凭证）；应收应付（由出入库自动生成）、收付款核销（自动核销、折让 / 抹零、多收转预收预付、冲抵预收预付、冲账单、挂接应付与应收应付对冲）、账龄分析、往来汇总与对账单、发票与数电票、供应商对账；出纳日记账与资金日报、其他收入 / 费用支出单（收支类别）、账户调拨、费用报销与借款、银行对账、资金计划；固定资产与折旧、领用调拨履历、资产盘点、低值易耗品；存货成本核算（月末一次加权平均 / 移动加权 / 先进先出）、库龄分析；预算编制、执行分析与预算控制；币种汇率与期末调汇。业务单据一键生成凭证（见「财务管理」）
- **智能（AI）**：接入国产大模型（DeepSeek、通义千问、智谱 GLM、Kimi、豆包等 OpenAI 兼容服务），按租户配置模型、功能开关与每月用量上限；AI 问数（自然语言提问，在提问人的权限范围内调用查询工具回答，流式输出）、智能录入、数据整理、智能报告；业务模块通过 `framework/ai` 契约提供查询工具、录入目标、整理来源、报告来源（见「智能（AI）」）
- **仓库管理**：仓库、库位、物料（批次 / 序列号管理、安全库存、多规格 SKU、辅助单位与条码、商品图片、价格列）；入库单、出库单、调拨单（含在途调拨）、盘点单（草稿 → 确认后更新库存）、组装拆卸、冲销；库存查询（明细 / 按物料汇总、低于安全库存预警、临期提示、实时移动加权均价与库存金额、经营历史）、收发存汇总、库存流水、批次与序列号追踪、库存冻结；库位区域与上架推荐，手机 / PDA 移动作业（扫码收货、上架、盘点）（见「仓库管理」）
- **系统管理**：用户、部门（树形）、角色、菜单（目录/菜单/按钮三级权限）、字典（系统字典 / 业务字典，见「SaaS 多租户」）
  - 部门管理：左侧组织架构树，右侧部门信息与成员，可直接新增成员、添加已有用户、批量调整部门；部门负责人关联用户，即审批流程中的「部门主管」
  - 角色管理：左侧角色列表（含成员数），右侧按「基本信息 / 菜单权限 / 数据权限 / 成员」分页签管理，未保存修改有提示
- **流程中心**：仿钉钉的流程设计器（审批人 / 抄送人 / 条件分支 / 并行分支，依次审批、会签、或签）+ 表单设计，一键发布为 BPMN 流程；发起申请、我的待办 / 已办 / 申请、抄送我的、流程实例管理；同意、拒绝、转交、撤回、终止，审批记录与流程进度图。业务单据可通过 `FlowApi` 接入审批（见「工作流」）
- **SaaS 多租户**（可选，`lemon.tenant.enabled`）：共享数据库按 `tenant_id` 隔离；租户、租户套餐（限定可用菜单，可按功能模块勾选）、按行业模板（跨境电商卖家、国内电商卖家、商贸批发、全部功能）开通租户、到期时间与账号数量上限；新租户自动开通管理员并初始化基础数据（见「SaaS 多租户」）
- **数据权限**：角色可配置 全部 / 自定义部门 / 本部门 / 本部门及以下 / 仅本人，多角色取并集；声明式注解，业务模块可直接复用
- **系统监控**：在线用户（强制下线）、操作日志、登录日志（均带 IP 归属地）、服务监控（CPU/内存/JVM/磁盘）、缓存监控（Redis 指标、命令统计、缓存管理）、定时任务（Cron、启停、立即执行、执行日志）
- **首页**：数据概览、通知公告（置顶优先、未读标记）、业务待办（各模块汇总的待处理事项）、近 7 天登录趋势、最近操作
- **个人中心**：修改资料、上传头像、修改密码、绑定钉钉 / 企业微信 / 飞书账号
- **第三方集成**：钉钉、企业微信、飞书（每个租户接入自己的应用）——扫码登录与应用内免登、站内消息推送到应用消息和群机器人、通讯录同步（按手机号绑定或自动创建部门和账号）（见「平台功能」）
- **平台功能**：通知公告（按全员 / 部门 / 角色发布，阅读统计）、站内消息（审批提醒、到期提醒、预警、公告）、Excel 导出 / 导入、单据附件、单据打印、字段变更历史、参数设置（登录验证码、密码策略、会话、水印等）（见「平台功能」）
- **权限**：接口级 `@PreAuthorize`、按钮级 `v-perm`、菜单动态路由；修改角色/菜单后立即生效
- **登录会话**：JWT + 服务端会话，退出登录、强制下线、停用用户、重置密码后 token 立即失效
- **多语言**：简体中文 / 英文，界面、菜单、字典、后端提示、打印按语言显示，一键切换（见「多语言」）
- **小程序**：微信小程序（`lemon-mp`）——经营数据、平台订单、扫描发货、头程签收、退货退款、审批、消息、通知公告、工作台、商品速查、快速开单 / 快速入库、单据草稿、库存查询与扫码作业，微信绑定已有账号后免密登录（见「小程序」）
- **界面**：多标签页、面包屑、全屏、固定页头且只有表格滚动、表格列设置/密度、字典标签、图标选择器；**界面设置**（顶栏「界面设置」按钮）：浅色 / 深色 / 跟随系统、主题色（预设色块或自定义取色）、四种布局（顶部模块 + 侧边菜单、侧边菜单、顶部菜单、双栏）、多标签页开关、紧凑模式、界面语言，每个用户一份保存在服务端，换浏览器 / 设备登录后恢复

## 快速开始

### 1. 后端

dev 环境默认连接本机 MySQL `localhost:3306/lemon_ecom`（root / root）和本机 Redis，可用环境变量 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 覆盖。

工作流引擎的 `ACT_` 开头的表由 Flowable 在启动时自动创建 / 升级，不在 `init.sql` 中。MySQL 的 `DB_URL` 需要带上 `nullCatalogMeansCurrent=true`（dev 默认已带），否则 Flowable 可能误读其它库的表结构。

```bash
mysql -uroot -p -e "CREATE DATABASE lemon_ecom DEFAULT CHARSET utf8mb4"
mysql -uroot -p lemon_ecom < sql/init.sql   # 注意：会删除并重建全部表
./gradlew bootRun
```

Docker 部署：`docker/` 目录提供后端、前端（Nginx）镜像的 Dockerfile 和 `docker-compose.yml`（MySQL + Redis + 后端 + 前端），`cd docker && cp .env.example .env && docker compose up -d --build` 一键启动；`./docker/build.sh` 构建、推送镜像。

打包：`./gradlew build` 生成 `lemon-admin/build/libs/lemon-ecom.jar`，`java -jar lemon-ecom.jar --spring.profiles.active=prod` 运行。运行后端需要 MySQL 和 Redis，本机没有时用上面的 Docker 部署。`./gradlew bootTestRun`（H2 内存库 + 内存缓存）和 `./gradlew test` 依赖没有公开的测试代码（`src/test`），公开仓库的检出中不可用：`bootTestRun` 会按 dev 环境启动并连接本机 MySQL。

### 数据库升级

新建的库执行 `sql/init.sql` 得到最新结构；已有的库在新版本启动时由 `framework/upgrade/SchemaUpgrader` 自动执行 `lemon-admin/src/main/resources/db/upgrade/*.sql` 中还没有执行过的脚本（按文件名顺序，执行记录在 `sys_schema_upgrade`，多个实例同时启动时用 MySQL 命名锁互斥），升级前请先备份数据库。`lemon.upgrade.enabled=false`（环境变量 `LEMON_UPGRADE_ENABLED`）时关闭，由运维手工执行脚本并登记。

编写脚本：文件名 `<yyyyMMdd>_<两位序号>_<名称>.sql`，已发布的脚本不再修改；一条 `ALTER TABLE` 只改一列，删除列、索引也是一条只删一个；MySQL 的 DDL 不能回滚，失败后会整个脚本重新执行，表、列、索引已存在，或要删除的列、索引已不存在时自动跳过，写数据的语句要能重复执行（`WHERE NOT EXISTS`）；脚本不经过租户拦截器，业务数据要自己处理 `tenant_id`。同样的变更写进 `init.sql`，并在它末尾的 `sys_schema_upgrade` 中登记文件名（`SchemaUpgradeTests` 会检查）。测试环境不执行升级脚本。

### 多环境配置

| 环境 | 配置文件 | 数据库 | 缓存 |
| --- | --- | --- | --- |
| dev（默认） | `application-dev.yml` | 本机 MySQL | 本机 Redis |
| prod | `application-prod.yml` | 全部取环境变量，无默认值 | Redis |

切换环境：`--spring.profiles.active=prod`。常用环境变量：`DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`、`JWT_SECRET`（生产必须设置，至少 32 字节）、`LEMON_CREDENTIAL_KEY`（加密保存店铺等平台授权的密钥，为空时用 `JWT_SECRET`；更换密钥时把原来的密钥填在 `LEMON_CREDENTIAL_OLD_KEYS`，逗号分隔）、`LEMON_JOB_POOL_SIZE`（定时任务线程数，默认 6）、`LEMON_TENANT_ENABLED`（SaaS 多租户）、`LEMON_DEMO_ENABLED`（演示模式）。

**演示模式**（`lemon.demo.enabled`，环境变量 `LEMON_DEMO_ENABLED`，默认 `false`）：用于搭建对外演示环境。开启后所有用户只能查看，除 GET 以外的请求都会被 `framework/demo/DemoModeInterceptor` 拦截并提示「演示模式下不能新增、修改、删除数据」；登录、退出、标记消息已读，以及用 POST 传参的只读查询（上架建议、单据打印、批量取附件等）在 `lemon.demo.allowed-paths` 白名单中放行。顶部导航和登录页显示「演示模式」提示（`GET /auth/config` 返回 `demoMode`）。定时任务不受影响。新增用 POST 传参的只读查询接口时，要把路径加到白名单。

头像等上传文件保存在 `lemon.upload.path`（默认 `./uploads`），通过 `/api/files/**` 访问。

### 客户端 IP 与归属地

- 后端开启了 `server.forward-headers-strategy: native`：请求来自**内网代理**（10/8、172.16/12、192.168/16、127/8 等）时，才会采用 `X-Forwarded-For` 中的地址作为客户端 IP；外部直接伪造该请求头无效。代理不在内网时，用 `server.tomcat.remoteip.internal-proxies` 配置代理地址（正则）。
- 本地开发时 Vite 代理已开启 `xfwd`。在本机访问看到的是 `127.0.0.1 / 内网IP`，属于正常现象。
- 生产环境 Nginx 示例：

```nginx
location /api/ {
    proxy_pass http://127.0.0.1:8080;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
}
```

- 归属地使用 [ip2region](https://github.com/lionsoul2014/ip2region) 离线库（`lemon-framework/src/main/resources/ip2region/ip2region_v4.xdb`），启动时加载到内存，不调用任何外部接口。下载最新的 `ip2region_v4.xdb` 覆盖即可更新数据。目前只内置 IPv4 库，公网 IPv6 显示「未知」。

### 2. 前端

```bash
cd lemon-web
npm install
npm run dev
```

访问 http://localhost:5173，`/api` 会代理到 http://localhost:8080。

默认账号：

| 账号 | 密码 | 说明 |
| --- | --- | --- |
| admin | admin123 | 超级管理员（角色编码 `admin`），拥有全部权限 |
| test | admin123 | 普通用户（研发部），只能查看各页面，没有增删改权限；数据权限为「本部门及以下」；可以在流程中心发起、审批自己的流程 |

## 权限模型

`sys_user` ⇄ `sys_user_role` ⇄ `sys_role` ⇄ `sys_role_menu` ⇄ `sys_menu`

`sys_dept`（树形，`leader_user_id` 为负责人）⇠ `sys_user.dept_id`；`sys_role.data_scope` + `sys_role_dept`（自定义数据权限的部门）

`sys_menu.type`：`M` 目录、`C` 菜单（对应前端页面）、`F` 按钮（只有权限标识）。

菜单层级：一级目录是**模块**，和「首页」一起显示在页面顶部的导航栏；侧边栏只显示当前模块的菜单，在首页、个人中心等不属于模块的页面显示模块列表（默认的「顶部模块 + 侧边菜单」布局，其他布局见「界面设置」）。模块下可以再建一层目录作为侧边栏的**分组**（如 订单管理 → 订单处理 / 售后客服 / 订单设置），分组不填路由地址，页面地址仍拼接在模块路径之后（`/scm/purchase`）。切换模块时回到该模块上次打开的页面；移动端抽屉显示完整的菜单树。新增页面放在对应的分组下，并给需要的角色勾选（勾选页面会自动勾选所在分组和模块）。

权限分两层：

| 层级 | 控制什么 | 配置位置 |
| --- | --- | --- |
| 功能权限 | 能看到哪些菜单、能调用哪些接口、能点哪些按钮 | 角色管理 →「编辑」→ 菜单权限 |
| 数据权限 | 能看到、能操作哪些部门的数据 | 角色管理 →「数据权限」（按钮权限 `sys:role:dataScope`） |
| 店铺数据权限（电商） | 电商各页面能看到哪些店铺的数据：负责的店铺（店铺负责人）+ 被授权的店铺；超级管理员和数据权限为「全部数据」的角色不受限制 | 电商 → 运营 →「店铺授权」（按钮权限 `ecom:storeAuth:edit`），或平台店铺的负责人 |

角色成员的增减使用独立的按钮权限 `sys:role:assignUser`。

内置角色（按岗位预置菜单和按钮权限，可在「角色管理」中调整；所有内置角色都有流程中心的个人页面、费用报销和借款申请，普通用户为只读）：

| 角色 | 编码 | 数据权限 | 权限范围 |
| --- | --- | --- | --- |
| 超级管理员 | admin | 全部 | 全部权限 |
| 普通用户 | common | 本部门及以下 | 所有页面只读（含通知公告管理页） |
| 总经理 | gm | 全部 | 业务模块只读 + 进销存报表、电商看板与利润分析；审核、关闭采购订单和头程货件 |
| 采购员 | purchaser | 本部门 | 采购订单（审核在流程发布后即提交审批）、采购入库退货、补货建议、供应商与供货价格（含供应商资料合并）；库存、物料只读 |
| 电商运营 | ecom | 本部门及以下（电商数据按店铺授权，只看到负责和被授权的店铺） | 店铺与在线商品、平台订单出库发货、退货退款、头程货件、平台结算与广告、补货建议、ASIN 监控、促销、运营目标与绩效；库存、物料只读 |
| 仓库管理员 | warehouse | 全部 | 仓库全部单据与资料、采购收退货、平台订单出库、头程货件发运与签收、手机 / PDA 扫码作业 |
| 会计 | accountant | 全部 | 财务全部功能（凭证、往来、资产、成本、预算、结账）；采购单据、平台结算只读 |
| 出纳 | cashier | 全部 | 收付款、预收预付、银行对账、报销借款付款、其他收支（含收支类别）；账簿、应收应付、发票只读 |

防越权规则（非超级管理员）：不能分配超级管理员角色；不能授予自己没有的菜单权限；不能授予超出自己范围的数据权限；不能修改超级管理员角色；不能重置密码、修改、停用、删除超级管理员账号。角色、菜单、部门变更后权限缓存立即清理。

- **后端接口权限**：`@PreAuthorize("@ss.hasPerm('sys:user:add')")`，见 `framework/security/PermissionService`。
- **操作日志**：在接口上加 `@OperLog(title = "用户管理", type = OperType.INSERT)` 即自动记录（异步写库，密码字段自动脱敏）。
- **前端菜单/路由**：登录后请求 `/auth/menus`，按菜单的 `component` 字段（相对 `lemon-web/src/views`，如 `system/user/index`）动态注册路由，见 `lemon-web/src/router/index.js`。
- **前端按钮权限**：`v-perm="'sys:user:add'"`；用在 `a-popconfirm` 这类没有根元素的组件上时，需要外面再包一层元素。

## SaaS 多租户

开关 `lemon.tenant.enabled`（环境变量 `LEMON_TENANT_ENABLED`，默认 `false`）。关闭时只有平台租户，行为与单租户系统完全一致；开启后：

- **隔离方式**：共享数据库、共享表，业务表都有 `tenant_id` 列（唯一约束为「原列 + tenant_id」，编码、单号在租户内唯一）。使用 MyBatis-Plus 的多租户插件 `TenantLineInnerInterceptor`，所有 SQL（包括 mapper XML 中的 JOIN、子查询、UNION）自动追加 `tenant_id = 当前租户`，INSERT 自动填充，业务代码不需要关心租户。插件只在开启时注册。
- **字典**：分为系统字典和业务字典（`sys_dict_type.kind`）。**系统字典**的取值由程序内置（状态、单据类型、业务类型等，代码按取值判断），全平台共用一份（`sys_dict_data.tenant_id` = 1），平台在「字典管理」中只能修改名称、颜色、排序、备注，不能新增、删除取值或修改键值。**业务字典**是纯分类（客户等级、出入库类别、品牌、电商站点、运输方式、退货原因等），每个租户各自一份：新租户开通时由 `SysDictTenantInitializer` 从平台复制，之后由租户管理员在「系统管理 → 业务字典」（`sys:bizdict:*`）中新增、改名、停用；程序依赖的取值标记为内置（`builtin`），不能删除、不能改键值。需要层级、在业务页面维护的分类（如物料分类）由业务模块建表，实现 framework 的 `DictSource` 后仍可按字典类型读取（`SysDictService` 优先取 `DictSource`，只读、不缓存，不出现在字典管理中）。字典类型的编码和种类保存后不能修改。字典数据表不由租户插件处理，由 `SysDictService` 按种类指定租户；按类型查询的缓存为 `dict:{type}`（系统）/ `dict:{租户}:{type}`（业务）。个别业务字典的取值需要附带一个数字时（如发票类型的税率），由使用它的模块声明 `framework/dict/DictExtension` Bean（字典类型、名称、小数位、范围），字典页面多显示一列「扩展值」并必填、按范围校验，存于 `sys_dict_data.ext_value`（新租户随业务字典复制），业务代码用 `DictLookup.extValues(字典)` 读取，前端字典数据带 `extValue`；没有声明的字典不保存扩展值。业务模块保存业务字典字段时用 framework 的 `DictLookup.check(字典, 值, 字段名称键)` 按当前租户的字典校验，不要在代码里写死允许的取值；mapper XML 中关联 `sys_dict_data` 取名称时要加租户条件（系统字典 `tenant_id = 1`，业务字典用 `TenantContext.currentOrPlatform()`）。
- **平台共享的表**（没有 `tenant_id`）：菜单、字典类型（字典数据见上）、定时任务、租户与套餐，以及只以全局 ID 关联的用户角色 / 角色菜单 / 角色部门关系表，见 `TenantProperties.ignoreTables`。
- **当前租户**：`framework/tenant/TenantContext`。已登录请求由 `JwtAuthenticationFilter` 按会话设置，登录接口按填写的租户名称设置，`@Async` 线程由 `TenantTaskDecorator` 传递，定时任务由调度器按租户逐个执行（日志汇总各租户结果）。没有租户上下文时访问租户表直接报错，避免漏加条件。需要切换时用 `TenantContext.callAs(tenantId, ...)`。
- **平台租户**（ID 1，`init.sql` 中的「柠檬科技」）：不受套餐限制，管理租户和套餐；菜单、字典、参数设置、租户、服务监控、缓存监控、定时任务是平台专属功能（`PlatformFeatures`），不能加入套餐，其他租户即使被分配也不生效。超级管理员 = 平台租户中的 `admin` 角色。
- **租户套餐**：限定租户可用的菜单。其他租户的 `admin` 角色是租户管理员，菜单与套餐一致、随套餐修改自动同步；其他角色的权限也以套餐为上限。
- **功能模块与行业模板**（`SysFeatureCatalog`）：把菜单归为 14 个功能模块（基础平台必选；跨境电商；采购、销售出库 / 退货记录、进销存报表；库存、仓储作业；总账、应收应付、资金费用、资产、成本核算、预算分析；智能），模块按菜单 ID 定义（含其下全部菜单），声明依赖的模块（如跨境电商依赖库存、销售记录和应收应付）；行业模板（跨境电商卖家、国内电商卖家、商贸批发、全部功能）是模块的组合。新建租户可「按行业模板」开通：选择行业后勾选的模块可再调整，保存时使用菜单完全相同的已有套餐，没有时按行业名称新建套餐（`SysFeatureService.resolvePackage`）；编辑套餐时也可按模块勾选，再在菜单树中细调（前端 `components/system/FeaturePicker`）。**新增页面放在已有分组下会自动归入对应模块，放在新位置时需要在 `SysFeatureCatalog` 中登记**，`TenantTests.industryTemplate` 检查每个页面都属于某个模块。
- **新建租户**：开通根部门、租户管理员账号（首次登录需改密码）、复制平台的内置岗位角色（菜单取与套餐的交集），再由各模块的 `TenantInitializer` 从平台复制基础数据：币种、会计科目和收支类别（`FinTenantInitializer`），物料分类、规格属性和价格列（`WmsTenantInitializer`），业务字典和预置的打印格式（`SysDictTenantInitializer`、`SysPrintTenantInitializer`），流程模型（`WfTenantInitializer`，未发布的草稿，审批角色换成新租户中的角色）。
- **租户生命周期**：停用或到期后无法登录，已登录的会话立即失效；删除只删除租户记录（业务数据保留）；账号数量达到上限后不能再新增用户。
- **工作流**：流程定义按租户部署（`tenantId`），同一流程标识在各租户独立编号版本；流程实例查询都带租户条件。
- **登录**：开启后登录页显示「租户」输入框（`GET /auth/config` 返回 `tenantEnabled`），用户名只在租户内唯一。

写新代码时注意：
- 新建业务表都要加 `tenant_id BIGINT NOT NULL DEFAULT 1`，唯一约束末尾加 `tenant_id`；平台共享的表登记到 `TenantProperties.ignoreTables`。
- 不要写 `INSERT ... SELECT`：插件对它的处理不完整（SELECT 有 JOIN 时追加的列名有歧义，UNION 不加条件），先查询再批量 `INSERT ... VALUES`。
- 不要用 `TRUNCATE`，开启 SaaS 时改用带条件的 `DELETE`（示例 `SysOperLogService.clean`）。
- 新增缓存时，按用户名、编码等租户内唯一的值作 key 要带上租户 ID（示例 `PasswordPolicy`）。
- 新租户需要的基础数据，在本模块实现 `TenantInitializer`。

## 数据权限

数据权限是框架能力（`framework/security/datascope`），基于 MyBatis-Plus 的数据权限拦截器实现，业务代码只需要声明「哪张表、哪一列表示所属部门、哪一列表示所属用户」：

```java
// 标注在 Service 的查询方法上，方法内对 biz_order 表的查询自动追加：
//   AND (biz_order.dept_id IN (当前用户可访问的部门) OR biz_order.create_by = 当前用户)
// 列表和分页 count 都会生效
@DataPermission(table = "biz_order", deptColumn = "dept_id", userColumn = "create_by")
public PageResult<BizOrder> page(...) { ... }
```

- 用户的数据权限范围（`DataScope`）在登录用户加载时计算，随权限缓存一起缓存，见 `SysDataScopeResolver`。
- 无法使用注解时（同一个类内部调用、修改前的权限校验）用编程方式：`DataPermissionContext.execute(rule, () -> ...)`，示例见 `SysUserService.checkDataScope`。
- 只建议用在查询上：写操作中的唯一性校验等查询不应受数据权限影响。
- 没有启用规则的 SQL 不会被解析，不影响其它查询的性能。
- 业务模块可以注册附加的行级过滤（`framework/security/datascope/RowFilterInterceptor`），加在数据权限之后、分页之前。电商的**店铺数据权限**就是这样实现的：电商的全部接口（`@RestController`）、AI 工具、首页待办执行期间，`EcomStoreScopeAspect` 按当前用户计算可见店铺（负责的店铺 `ecom_store.owner_id` + 店铺授权 `ecom_store_member`），`EcomStoreScopeInterceptor` 给查询中每张带 `store_id` 列的 `ecom_` 表追加 `别名.store_id IN (可见店铺)`（表从数据库元数据自动识别，新表不用登记；允许为空的店铺列按「为空或可见」过滤，店铺表自身按 `id`）。UPDATE / DELETE 的目标表同样追加条件；按仓库统计占用、唯一性校验等需要全部店铺数据的查询用 `EcomStoreScope.unrestricted`。自动化规则以创建人的可见店铺执行。超级管理员、角色数据权限为「全部数据」的用户和定时任务不受限制；电商单据（订单、退货、头程货件、发货计划）不再按部门 / 制单人过滤，统一按店铺。代码中需要绕开时用 `EcomStoreScope.unrestricted(...)`，按 ID 读取单条用 `EcomStoreScope.require(...)`。详见「跨境电商 → 运营监控与团队」。

## 工作流

基于 [Flowable 8](https://www.flowable.com/open-source)（BPMN 2.0）。业务人员在「流程模型」中用仿钉钉的设计器设计表单和流程，发布后由后端转换为标准 BPMN 部署到引擎；用户和组织架构直接使用系统自己的表（不启用 Flowable IDM）。

### 使用

1. 「流程中心 → 流程模型」新建模型，点「设计」：
   - **表单设计**：单行 / 多行文本、数字、日期、下拉选择，字段值保存为同名的流程变量，条件分支中可引用。
   - **流程设计**：审批人（指定成员 / 指定角色 / 部门主管 / 发起人自己；依次审批 / 会签 / 或签；审批人为空时自动通过或转交超级管理员）、抄送人、条件分支（条件组之间「或」、组内「且」，必须有一个默认分支）、并行分支。
   - **部门主管**：从发起人所在部门向上数到第 N 级部门（所在部门为第 1 级），取该部门的负责人；该部门没有负责人或负责人就是发起人时继续向上查找，都没有时按「审批人为空」处理。部门负责人在「部门管理」中设置。
2. 保存并发布：每次发布生成一个新版本，已发起的流程继续按原版本运行。
3. 「发起申请」填写表单提交；审批人在「我的待办」中同意 / 拒绝 / 转交；发起人可在审批中撤回；管理员可在「流程实例」中终止。
4. 任一审批人拒绝，整个流程立即结束（包括其它并行分支），状态为「已拒绝」。

### 架构

```
framework/workflow          业务模块接入工作流的契约（不依赖流程引擎）
├── FlowApi                 发起 / 撤销流程、查询状态
├── FlowStatus              流程状态 RUNNING / APPROVED / REJECTED / CANCELED（字典 wf_status）
├── FlowFinishedEvent       流程结束事件（通过、拒绝、撤回、终止）
├── FlowTaskAssignedEvent   任务分配事件（可用于待办提醒）
└── identity                FlowIdentityProvider：工作流所需的用户、角色查询，由 system 模块实现

modules/workflow            Flowable 集成
├── model                   设计器 JSON 模型（与前端约定）：FlowNode 节点树、FormField 表单字段、条件运算符等
├── engine                  引擎扩展，不含页面业务逻辑
│   ├── bpmn                FlowDesignValidator 设计校验、BpmnModelConverter 节点树 → BPMN
│   ├── meta                FlowMetaService：读取随部署保存的流程设计（按流程定义 ID 缓存）
│   ├── assignee            审批人策略 AssigneeStrategy + 分派器 flowAssignee
│   ├── expression          条件计算 flowCondition
│   └── listener            结束监听（通过 / 拒绝）、抄送、任务分配事件
├── service                 模型发布、发起、待办 / 已办、审批、抄送、实例详情、FlowApi 实现
└── controller / entity / mapper / dto
```

关键设计：

- **BPMN 只描述流转结构**：审批人、分支条件等运行时配置不写进 BPMN，设计 JSON（`flow-design.json`）随 BPMN 放在同一个部署中，由表达式 Bean 按节点 ID 读取。每个流程定义版本都自带对应的设计，详情页按发起时的版本展示表单和进度。
- **审批节点 = 多实例用户任务 + 结果网关**：会签 / 或签 / 依次审批由多实例的完成条件实现；拒绝时设置 `wfRejected` 结束多实例，经网关流向终止结束事件（同时结束并行分支）。
- **条件在 Java 中计算**（`ConditionOperator`），不拼接表达式，避免表达式注入。
- **状态**保存在流程实例的 `businessStatus` 上，列表按状态筛选直接走引擎查询。
- **审批意见**使用 Flowable 的 Comment，处理结果另存为任务局部变量 `wfAction`，已办列表一次查询即可带出。

### 业务单据接入审批

业务模块只依赖 `framework/workflow`，不直接使用 Flowable：

```java
// 1. 声明业务流程及其变量（设计器的条件分支据此提供可选变量，「发起申请」中不显示该流程）
@Bean
public FlowBusiness orderFlow() {
    return FlowBusiness.of("order_approve", "订单审核", Variable.number("amount", "订单金额"));
}
// 然后在「流程模型」中设计并发布标识为 order_approve 的流程

// 2. 提交审批（当前登录用户为发起人）
String instanceId = flowApi.start("order_approve", "order:" + order.getId(), Map.of("amount", order.getAmount()));

// 3. 监听审批结果回写单据状态；@EventListener 与审批操作在同一事务中，抛异常会回滚审批
@EventListener(condition = "#e.processKey == 'order_approve'")
public void onOrderApproved(FlowFinishedEvent e) {
    Long orderId = Long.valueOf(e.businessKey().substring("order:".length()));
    orderService.updateStatus(orderId, e.status());
}
```

只需在提交后处理的副作用（发消息、调用外部系统）用 `@TransactionalEventListener`。

### 已接入审批的业务

`init.sql` 内置了下列流程模型（未发布），已按岗位设计好审批链：部门主管（按发起人部门向上查找）→ 会计等职能审核 → 达到金额等条件时总经理审批，并抄送出纳、仓库等相关角色，具体见每个模型的备注和设计。各业务的流程变量在 `modules/<模块>/service/<模块>FlowBusinesses` 中声明，流程详情中显示为「业务信息」，流程图中的条件按变量名称显示（详情返回 `variables`）。未发布或停用时业务单据直接生效；在「流程模型」中调整审批人并发布后，对应操作改为提交审批，审批通过后生效，拒绝或撤回后恢复原状态。审批人为角色时，需要在「用户管理」中给对应人员分配角色（总经理、会计等内置角色）：

| 流程标识 | 业务 | 审批通过后 |
| --- | --- | --- |
| `scm_purchase_order` | 采购订单审核（流程变量 `amount` 价税合计、`wholeDiscount` 整单优惠、`orderNo`） | 订单变为已审核 |
| `scm_order_change` | 已审核采购订单的变更单（流程变量 `kind`、`amountDelta` 金额变化、`wholeDiscount` 变更后整单优惠、`wholeDiscountDelta`） | 变更生效，订单版本加 1 |
| `wms_stock_doc` | 手工出入库单、调拨单的确认（流程变量 `kind`、`bizType`、`totalQty`、`docNo`） | 更新库存 |
| `wms_check` | 有差异的盘点单确认（流程变量 `gainQty`、`lossQty`、`diffLines`、`docNo`） | 调整库存 |
| `fin_voucher` | 凭证：由制单人「提交审批」，不能再直接审核（流程变量 `amount` 借方合计、`voucherNo`） | 已审核（审核人为审批人） |
| `fin_payment` | 付款单（流程变量 `amount` 实付本位币、`settleNo`） | 核销应付单（审批中不核销、不计入账龄、不能生成凭证） |
| `fin_expense` / `fin_loan` | 费用报销、员工借款 | 待付款 |
| `ecom_inbound` | 头程货件提交发运（流程变量 `amount` 头程费用合计、`totalQty` 数量合计、`storeName` 店铺；`init.sql` 没有预置模型，需要审批时在「流程模型」中新建该标识的流程） | 发运，生成在途调拨单 |

另外内置了四个可在「发起申请」中直接发起的通用流程（带表单，初始化即发布）：出差申请（≥ 5 天或费用 ≥ 1 万元时上级主管审批，抄送会计）、用印申请（公章、合同专用章需总经理审批，其他抄送总经理）、物品领用（抄送仓库）、通用审批（部门主管 → 上级主管）。发布需要引擎部署，`init.sql` 只写模型：应用启动时 `WfBuiltinPublisher` 为平台租户发布从未发布过的这四个模型，新租户复制流程模型时（`WfTenantInitializer`）一并发布（设计不完整的跳过，由管理员调整后手动发布）。销售订单（`scm_sales_order`）、订单变更（`scm_order_change`）与其他业务单据一样预置了未发布的模型。

### 扩展

| 扩展点 | 做法 |
| --- | --- |
| 审批人类型（发起人自选、表单中的人员字段等） | `AssigneeType` 加枚举值 + 实现一个 `AssigneeStrategy` 的 Spring Bean，前端 `ASSIGNEE_TYPES` 加选项 |
| 条件运算符 | `ConditionOperator` 加枚举值，前端 `OPERATORS` 加选项 |
| 表单字段类型 | `FormFieldType` 加枚举值（实现校验与转换），前端 `FIELD_TYPES` 和 `FormRender` 加对应控件 |
| 待办提醒 | 监听 `FlowTaskAssignedEvent`（`WfNotifyService` 已发送站内消息） |
| 新的节点类型 | `NodeType` 加枚举值，在 `BpmnModelConverter` 中转换、在 `FlowDesignValidator` 中校验，前端设计器增加节点 |

### 权限标识

| 菜单 | 权限 |
| --- | --- |
| 发起申请 | `wf:start:list` |
| 我的待办（含同意 / 拒绝 / 转交） | `wf:task:todo` |
| 我的已办 | `wf:task:done` |
| 我的申请（撤回只能由发起人操作） | `wf:instance:mine` |
| 抄送我的 | `wf:copy:list` |
| 流程模型 | `wf:model:list`、`wf:model:add`、`wf:model:edit`（含设计）、`wf:model:deploy`、`wf:model:remove` |
| 流程实例（可查看全部流程详情） | `wf:instance:list`、`wf:instance:cancel`（终止） |

流程详情只有发起人、审批人（含转交过的）、抄送人和有 `wf:instance:list` 权限的用户可以查看；任务只能由当前审批人处理。

## 仓库管理

代码在 `modules/wms`，前端 `views/wms`、`components/wms`。

### 概念

| 概念 | 说明 |
| --- | --- |
| 库存位置 | 仓库 + 库位 + 物料 + 批次，对应 `wms_stock` 一行。库位可不指定（`location_id = 0`），未启用批次管理的物料批次号为空串 |
| 批次管理 | 物料启用后，出入库必须填写批次号；首次入库时登记批次及生产日期、有效期（`wms_batch`）。出库选择库位 / 批次（`StockSlotSelect`、`StockPicker`）时显示批次的生产日期、有效期，出入库单、进销存单据详情的批次列随批次带出登记的日期（明细的 `batchProductionDate` / `batchExpiryDate`，只读关联 `wms_batch`） |
| 序列号管理 | 物料启用后，数量必须为整数，出入库逐个登记序列号；`wms_serial` 记录每个序列号当前位置和是否在库，`wms_serial_log` 记录完整轨迹 |
| 单据 | 入库、出库、调拨共用 `wms_stock_doc`（`kind` 区分），盘点为 `wms_check`。草稿可以修改、删除，**确认后才更新库存**，不能再修改 |
| 库存流水 | 每次库存变动一条（`wms_stock_flow`），数量带正负号 |
| 物料分类 | 多级树（`wms_material_category`，每个租户一份，最多 5 级，`WmsMaterialCategoryService`），在「物料管理」页左侧的分类树中维护（按钮权限 `wms:material:category`：新增下级、编辑、删除、拖动排序 / 改上级，节点显示该分类及其下级分类的物料数）；不单独设菜单。物料（`wms_material.category`）以及凭证科目设置、低值易耗品领用都按**分类编码**关联（编码保存后不能修改，新增时留空自动生成 `C0001`…），所以改名、移动、调整层级不影响已有数据。分类有祖级 ID 路径 `ancestors`（如 `0,3,7`）：**按分类筛选时包含下级分类**——Java 中用 `tree().subtree(编码)`，mapper XML 中 `m.category IN (<include refid="com.lemon.erp.modules.wms.mapper.WmsMaterialCategoryMapper.subtreeCodes"><property name="code" value="q.category"/></include>)`（物料管理、库存查询、收发存、库龄、进销存报表与商品分析都是如此；进销存报表按分类汇总后穿透只取该分类本身，`JxcQuery.drillCategory`）；**按分类匹配规则时下级分类沿用上级的设置**，最近的优先（`MaterialCategoryTree.lineage`：凭证科目设置（含预置科目，如低值易耗品的下级分类也是周转材料）、低值易耗品领用）。按分类汇总的报表按物料的分类编码分组，名称显示完整路径（如「电子元器件 / 电阻」）。同一上级下名称不重复；停用的分类及其下级不能再给物料选用（`checkUsable`，已有物料不受影响）；有下级、被物料引用、被其他单据引用（`ReferenceGuard`，`RefType.MATERIAL_CATEGORY`，各模块按编码只读关联分类表检查）或内置（原材料、半成品、成品、低值易耗品，程序按编码使用）的不能删除。物料导入的「分类」列可填分类编码、完整路径（`电子元器件/电阻`，`/` 两侧空格可有可无）或不重名的分类名称（`MaterialCategoryTree.resolve`，智能录入同此规则），导出为完整路径。原来的业务字典 `wms_material_category` 已迁移为一级分类并删除；分类服务实现 framework 的 `DictSource`，按字典类型 `wms_material_category` 读取（`/system/dict/data/type/...`、`DictLookup`、按字典显示名称的报表）时提供「编码 → 完整路径」（只含可选用的分类），前端 `<DictTag type="wms_material_category">` 照常使用；选择分类用 `components/wms/MaterialCategorySelect.vue`（树形，`usable-only` 用于表单），分类数据用 `composables/useMaterialCategories`（全局缓存，维护后 `reload`）。新租户由 `WmsTenantInitializer` 按层级复制平台的分类 |

物料发生过库存业务后，批次 / 序列号管理方式不能在物料表单中修改，改用物料列表「更多 → 批次管理」（`WmsMaterialTrackingService`，`GET/PUT /wms/material/{id}/tracking`，权限 `wms:material:edit`）切换：

- **启用批次管理**：已有库存没有批次号，按库存位置（仓库 + 库位）整体归入填写的批次（默认「期初」，可填生产日期、有效期，登记到 `wms_batch`），在库序列号同步归入该批次；之后出入库必须填写批次号，出库时可选择该批次；
- **停用批次管理**：各批次的库存按库存位置合并为无批次（数量、冻结数量相加，删除合并掉的记录），在库序列号的批次清空；历史流水、序列号轨迹和批次登记保留原批次号，批次追溯照常查询；之后出入库不再要求批次（填写的批次号被清空）；
- 写入物料编码、条码、包装条码前先取租户级互斥锁 `WmsMaterialService.lockScanCodes()`，再锁物料行，查重用加锁读取（普通读取看不到其他事务刚提交的占用），是否重复以数据库的比较规则为准（不区分大小写），不在 Java 中比较；
- 两者都不改变任何库存位置的数量合计，不产生库存流水、不影响成本；切换时先锁物料的实时成本记录（`WmsMaterialCostMapper.selectForUpdate`），与库存变动互斥；切换记入物料的变更记录；
- **序列号管理**只能在库存为 0 时切换：启用需要为每件在库物品登记序列号（相当于一次盘点），停用会使在库序列号的状态失真，都应先出库或盘点调整到 0；多规格款式没有库存，不在这里切换（在 SKU 上切换）；
- **进行中的单据阻止切换**（按已确定的批次 / 序列号执行、不再按物料的管理方式重新规范）：在途调拨、审批中的仓库单据、草稿或审批中的盘点单（`WmsTrackingMapper`）、仍冻结的库存（`wms_stock_hold`），以及其他模块实现 `wms` 的 `MaterialTrackingGuard` 登记的单据。草稿的出入库单、进销存单据草稿、组装拆卸不阻止：确认时按物料当前的管理方式重新校验（启用后须补填批次号，停用后自动清空）。

仓库、库位、物料被使用后不能删除，只能停用。

### 库存变动

所有库存变动都经过 `StockService.apply`，在单据确认的事务中执行，任一行失败整张单据回滚：

- 扣减用条件更新 `UPDATE ... SET qty = qty - ? WHERE ... AND qty >= ?`，并发确认也不会出现负库存；
- 出库、调出的序列号必须在该库存位置在库；已在库的序列号不能重复入库，已出库的可以重新入库（退货）；
- 确认时先把单据状态从草稿条件更新为已完成，防止重复确认；
- 盘点以**确认时**的库存为账面数量，库存调整为实盘数量。序列号物料按实盘序列号盘点：「按库存生成」时带出在库序列号，多出的盘盈入库、缺少的盘亏出库。
  盘点单可勾选「冻结仓库」：盘点完成前该仓库不能出入库、调拨。发布了 `wms_check` 流程时，有差异的盘点确认后先审批，通过后才调整库存；
- 库存预留（`wms_reservation`）不锁定库位批次，只保证「仓库可用库存 ≥ 全部剩余预留」：出库、调拨扣减库存后校验扣减的物料仍满足预留（盘亏除外），销售出库先核销本订单的预留；
- 销售出库（含平台订单出库）不能发出已过期的批次，过期的可「报废出库」（`SCRAP`，手工出库可选）或调拨到不良品仓。

单据号为「前缀 + 日期 + 4 位流水」（入库 RK、出库 CK、调拨 DB、盘点 PD），流水号存在 `wms_doc_sequence`，与单据在同一事务中生成。

### 冲销、在途与主数据扩展

| 功能 | 说明 |
| --- | --- |
| 冲销 | 已完成的手工出入库单、调拨单可「冲销」：生成红字单据（数量为负，`red_of` 指向原单），库存按原单反向变动（入库冲销要求库存仍在原库位）。业务单据（采购入库、销售出库、平台订单出库等）生成的须在业务单据中退货；成本核算按单据种类归集，红字单冲减原单 |
| 组装拆卸 | 「库存作业 → 组装拆卸」（`WmsAssemblyService`）：组装消耗子件得到成套件，拆卸把成套件拆为子件。草稿可修改删除，确认后在同一事务中生成并确认出库单、入库单（出入库类型 `ASSEMBLY`，来源单号为组装拆卸单号），之后不能修改，撤回时做一张反向的单据。成本核算（`FinCostService`）：组装的成套件、拆卸的子件按入库计入，组装的成套件成本 = Σ 子件数量 × 子件单价，拆卸时成套件成本（数量 × 单价）按子件数量 × 上期单价（或参考成本价，都没有时按数量）分摊；依赖顺序上组装的成套件在子件之后、拆卸的子件在成套件之后计算；出库数量计入其他出库但在凭证中拆出：借 入库物料的存货科目 / 贷 出库物料的存货科目（尾差计入待处理财产损溢），不进入盘盈盘亏。移动加权平均、先进先出的物料按单据逐笔取组装拆卸的入库成本。权限 `wms:assembly:list/add/confirm` |
| 在途调拨 | 调拨单勾选「在途」：确认时只调出（状态 TRANSIT），调入仓库「收货」后才入库。收货可填写收货日期（`wms_stock_doc.receive_date`，默认当天，不能早于调拨日期，按收货日期做结账校验）；调入流水按调出时的成本单价计价（`StockCostService.transferOutCosts`，调出、调入金额相抵），按仓库统计的收发存、经营历史、库龄中调入流水按收货日期统计。电商的头程货件发运时生成的就是一张在途调拨单（本地仓 → 平台仓），签收即调拨收货（见「跨境电商」） |
| 辅助单位与条码 | 物料可设条码和辅助单位（`wms_material_unit`，1 辅助单位 = 换算率 × 基本单位，可带包装条码）。库存、成本都按基本单位；采购订单、直接开单可按辅助单位录入（保存换算后的基本单位数量、单价及录入单位）；物料选择框可扫码（`/wms/material/barcode`） |
| 多规格物料（SKU） | 「规格属性」维护颜色、尺码等属性及属性值（`wms_attribute`、`wms_attribute_value`，属性值列名为 `attr_value`）。在物料上点「多规格」选择属性和属性值，按组合批量生成 SKU（`WmsVariantService.generate`）：每个 SKU 是独立的物料（编码 = 款式编码-属性值编码，规格 = 属性值，继承单位、分类、批次 / 序列号管理、计价方法等），`template_id` 指向款式，`wms_variant_value` 记录 SKU 的属性值；之后可补充属性值只生成新组合，属性不能中途增减。生成后原物料成为款式（`is_template = 1`）：不在物料选择中，`StockService.apply` 拒绝款式的库存变动；已发生库存业务的物料不能设为款式，款式下有 SKU 时不能删除，被 SKU 使用的属性值不能删除。多规格抽屉中两个属性时按矩阵显示各 SKU 的库存；采购订单可「按规格录入」，在款式的规格矩阵中填写数量后逐行加入明细；电商的在线商品只能映射到具体的 SKU，不能映射款式本身。新租户复制平台的规格属性（`WmsTenantInitializer`） |
| 复制物料 | 物料列表「更多 → 复制」：打开新增表单并带出原物料的资料（名称、规格、单位、分类、品牌、价格列、安全库存、默认仓库、参考成本、计价方法、批次 / 序列号、备注）和自定义字段，编码留空（按编码规则生成）、条码不带；保存时 `POST /wms/material?copyFrom=原物料ID`，后端再复制辅助单位（不含包装条码，条码不能重复）和图片（复制文件，两个物料的图片互不影响）。库存、批次、序列号等业务数据不复制。多规格款式 / SKU 复制为普通物料（只复制资料，不复制 SKU 和规格属性，可在新物料上重新生成多规格） |
| 商品图片 | 物料可上传多张图片（`wms_material_image`，`WmsMaterialImageService`）：png / jpg / gif / webp，单张不超过 5 MB，每个物料最多 10 张；排序最小的为主图，主图 URL 同步到 `wms_material.image_url`，物料列表、物料下拉（`/wms/material/options`）、库存查询（`StockView` / `StockSummaryView`）返回，列表显示缩略图、详情和「更多 → 图片」中可查看大图、上传、左右移动、设为主图、删除（查看 `wms:material:list`，维护 `wms:material:edit`）。图片保存在**公开文件目录**（`FileStorageService.storeImage`，`lemon.upload.path/material/yyyy/MM/随机名`，与头像相同），通过 `/api/files/**` 不登录即可访问（文件名为随机 UUID，不能枚举），电商的在线商品、商品速查和小程序直接展示商品图；图片列表与维护接口按物料权限校验，`POST /wms/material/images/urls`（body 为物料 ID 列表，最多 500 个，登录即可）返回 物料 ID → 图片 URL 列表（第一张为主图），供电商等前端取图。删除图片、删除物料时在事务提交后删除文件，上传后事务回滚时删除已保存的文件。小程序的库存查询、快速开单的商品搜索显示主图缩略图（`fileUrl` 转为完整地址） |
| 默认仓库、参考成本、计价方法 | 物料可设默认仓库 / 库位（录入单据时带出）、参考成本价（成本核算没有单价时按此计价，毛利分析未核算的期间也取此价）和存货计价方法（见财务管理「存货计价方法」） |
| 库位区域与类型、上架推荐 | 库位可设区域和类型（存储位、拣货位、收货暂存、发货暂存、不良品位），拣货路径按 区域 → 排序 → 编码；不良品位的库存不参与拣货建议。入库单、调拨单（调入库位）、采购入库、销售退货可「推荐库位」：为没有选库位的行按 物料默认库位 → 已有同批次库存的库位 → 已有该物料库存的库位 → 没有库存的空存储位 / 拣货位（同一次推荐中一个空库位只给一种物料）推荐（`POST /wms/location/putaway`） |
| 实时库存成本 | 按物料（全公司，不分仓库）维护移动加权平均成本 `wms_material_cost`（数量、金额、单价），由 `StockCostService` 在 `StockService.apply` 的同一事务中先按物料 ID 顺序加行锁（`WmsMaterialCostMapper.selectForUpdate`）再随库存变动更新；还没有成本记录的物料首次变动时初始化（数量 = 当前库存合计，单价 = 参考成本价）。供应商寄售仓的库存不计价。计价口径（`MovingAverage`，`StockChange.unitCost` 为空时按当前均价）：采购入库 = 行不含税金额（本位币，含整单优惠 / 订单优惠的分摊和计入存货的运费）/ 数量，采购退货按退货单的不含税单价冲减（不超过剩余金额）；销售出库（含平台订单出库）按当前均价，销售退货（含电商退货入库）按该订单原销售出库的实际成本（`ScmStockCosts`）；其他入库、期初入库按填写的成本价（有 `wms:stock:cost` 时表单默认当前均价；没有该权限的人只在草稿入库单上看到自己填写的成本价，确认后不返回；可改为 0，保存时需确认；期初导入不填时取参考成本价）；组装的成套件 = 子件出库成本合计，拆卸按 子件数量 × 当前均价 分摊成套件的出库成本；冲销按原单的实际成本反向；**盘点**：盘盈按盘点明细填写的成本价（`wms_check_item.cost_price`，表单默认当前均价（`/wms/stock/unit-cost` 只对 `wms:stock:cost` 开放，没有该权限时不带出），为空按确认时的均价），盘亏按当前均价，盘点单详情显示盘盈成本价和差异金额（已完成取实际流水的成本金额，未确认按均价估算）：当前均价、差异金额只给有「查看成本金额」权限的人，没有该权限的盘点人只在确认前看到填写的盘盈成本价（`costVisible`）；其他出库、部门领用按当前均价（出库本身就是按均价转出，没有更准确的来源成本）；调拨（含在途，电商头程货件）不改变数量和均价，流水按均价计价（在途调拨收货按调出时的成本单价）；**供应商寄售仓**的货物不计价，不能与本公司仓库互相调拨，只能在同一供应商的寄售仓之间调拨（`StockDocRules.checkConsignTransfer`），保证计价数量与库存一致；出完时剩余金额全部转出，数量为 0 时保留最后的单价。每条流水记录业务单价（来源单据的不含税单价）、成本单价、成本金额（与数量同号）和往来单位（ID + 名称快照，wms 不关联 scm 的表，由 scm 经 `StockDocRequest.withPartner` 传入）。库存查询显示均价、库存金额和合计（`/wms/stock/total`）；库存查询的行操作和物料资料中的「经营历史」（`/wms/stock/history`，前端 `components/wms/StockHistory.vue`）：选仓库（不选为全公司，不含调拨和供应商寄售仓）和日期范围，第一行为期初余额，之后每条流水的日期（单据业务日期）、单号（点击打开单据）、业务类型、往来单位、业务单价、成本价、入库 / 出库数量、结余数量、金额和结余金额；没有实时计价、按核算单价或参考成本价回填的流水标记 `wms_stock_flow.cost_estimated = 1`，成本价前显示「近似」标签。单价、金额需要 `wms:stock:cost`（后端不返回）。**这是业务参考成本**（库存金额、进销存报表的毛利、平台订单的商品成本），财务记账仍以月末成本核算（`FinCostService`，按物料的计价方法）为准，两者可能不同 |
| 仓库类型 | 普通 / 原料 / 成品 / 不良品 / 客户寄售仓 / 供应商寄售仓；不良品仓的库存不计入可用库存和补货建议。电商店铺的「平台仓」（FBA / 平台海外仓）也是一个普通仓库，在店铺资料中指定，平台配送订单从它出库、头程货件调入它（见「跨境电商」） |

### 权限

| 菜单 | 权限 |
| --- | --- |
| 入库单 / 出库单 / 调拨单 / 盘点单 | `wms:{in,out,transfer,check}:list`、`:add`、`:edit`、`:remove`、`:confirm`（确认并更新库存） |
| 库存查询、库存流水、批次与序列号 | `wms:stock:list`、`wms:flow:list`、`wms:trace:list`；均价、库存金额以及流水、经营历史中的单价金额 `wms:stock:cost`（内置角色：总经理、仓库管理员、会计） |
| 收发存汇总 | `wms:inout:list` |
| 物料、仓库、库位 | `wms:{material,warehouse,location}:list`、`:add`、`:edit`、`:remove`；价格列设置 `wms:material:priceLevel`；物料分类维护 `wms:material:category`（分类列表 `GET /wms/material-category` 登录即可访问）；复制物料 `wms:material:add`；商品图片查看 `wms:material:list`、维护 `wms:material:edit`；批次 / 序列号管理切换 `wms:material:edit` |
| 库存冻结 | `wms:hold:list`、`wms:hold:release`（手工放行） |
| 冲销、在途调拨收货 | `wms:{in,out,transfer}:reverse`、`wms:transfer:receive` |

入库、出库、调拨三种单据共用一套接口 `/wms/{in|out|transfer}`，权限标识按路径区分。单据按制单人部门 + 制单人做数据权限。仓库、库位、物料的下拉选项接口登录即可访问（物料下拉分页搜索，见「数据访问规范」中的主数据检索）；出库、调拨、盘点选择库存时，有对应单据新增 / 修改权限即可查询库存。

## 业务联动

业务模块单向依赖：`wms ← scm ← fin ← ecom`，下游调用上游的服务、监听上游的事件，上游不感知下游（例如供应链出入库确认后发布 `TradeDocConfirmedEvent`，财务监听后生成应收应付；财务删除凭证时发布 `VoucherDeletedEvent`）：

```
采购订单 ─审核─▶ 采购入库 / 退货 ──▶ 仓库入库 / 出库单（已确认，更新库存、批次、序列号、实时成本）
                       │ TradeDocConfirmedEvent
                       ▼
                    应付单 ─▶ 付款核销 ─▶ 凭证
平台订单（导入 / 同步）─出库─▶ 销售出库单（直接开单，客户 = 店铺对应的客户）──▶ 仓库出库单 ──▶ 应收单 ─▶ 收款核销 ─▶ 凭证
          │ 发货 ─▶ 填写运单、运费 ─事务提交后─▶ 回传平台（ChannelConnector）
          └ 退货退款 ─退货入库─▶ 销售退货单 ──▶ 仓库入库单 + 红字应收，冲减订单成本；登记退款 ─▶ 重算利润
平台结算（导入）─确认─▶ 佣金 / 配送费 / 退款回写订单、重算利润 ─▶ 平台费用按科目确认为红字应收（借 销售费用 / 贷 应收账款，结算周期结束日）─▶ 收款单（净额）冲抵后核销店铺客户的应收，多出部分转预收
头程货件 ─发运─▶ 在途调拨单（本地仓 → 平台仓）─签收─▶ 调拨收货，平台仓库存增加；(运费 + 关税 + 其他) ÷ 数量 = 单件头程成本 ─▶ 平台配送订单的物流成本
手工销售出库 / 退货（直接开单）──▶ 隐式订单 + 仓库单据 ──▶ 应收单（红字）
采购入库（运费：供应商代垫 / 本公司承担）─▶ 运费按行分摊计入存货成本 + 采购运费应付单
销售出库（运费：本公司承担 / 代垫运费；付承运商：现付 / 月结）─▶ 费用支出单（来源为出库单）或承运商应付 + 代垫运费时的客户应收
销售退货（客户代垫运费）─▶ 红字应收；采购退货（代垫运费）─▶ 红字应付 + 费用支出单或承运商应付
仓库流水 + 采购金额 ─▶ 月末成本核算 ─▶ 成本结转凭证
```

- 由业务单据生成的仓库单据保存即确认，`wms_stock_doc.source_no` 记录来源单号，库存不足、序列号不在库等错误会让整张业务单据回滚（平台订单批量出库时每张订单一个事务，失败的订单记为异常并返回原因）。
- 仓库的手工入库只能选「其他入库 / 寄售入库」，手工出库只能选「其他出库 / 报废出库」（`WmsConstants.MANUAL_IN_TYPES` / `MANUAL_OUT_TYPES`）；采购、销售等类型只由对应的业务单据生成，否则会绕过应收应付和成本归集。出入库单的类型下拉列出字典中的全部类型，业务单据生成的类型不可选并提示由哪种单据生成（前端 `components/wms/wms.js` 的 `AUTO_TYPE_SOURCES`，新增由业务单据生成的类型时同步登记）；出入库类型（`biz_type`）是系统字典，成本核算按它区分，不能由租户扩充。
- 收发类别（`wms_stock_doc.io_category`，可不填）：其他入库选「入库类别」（业务字典 `wms_in_category`），其他出库、报废出库选「出库类别」（`wms_out_category`），租户可在「业务字典」中新增类别，保存时按当前租户的字典校验（`DictLookup.check`）；其他类型和业务单据生成的单据为空，红字冲销单沿用原单的类别。列表可按类别筛选，打印表头含类型和类别。
- 采购入库 / 退货、销售出库 / 退货都是**保存即确认**，不能修改删除，错误通过退货冲回；平台订单出库生成的销售出库单同样如此，订单层面的撤销走退货退款。
- 财务报表类查询（成本核算读取仓库流水、采购金额）直接在 `fin` 的 XML 中关联上游表，不在上游模块增加只为财务服务的接口；电商的看板、利润分析和进销存报表同样在 `ecom` 的 XML 中只读关联 scm / wms / fin 的表。
- 单据号统一由 `DocNoService.next(前缀)` 生成：采购订单 CG、销售订单 XS（直接开单的隐式订单）、采购入库 CR、采购退货 CT、销售出库 XC、销售退货 XT、订单变更 BG、应收 YS、应付 YF、收款 SK、付款 FK、预收 YSK、预付 YFK、费用报销 BX、员工借款 JK、冲账单 CZ、应收应付对冲 DC、其他收入单 SR、费用支出单 ZC、供应商对账单 DZ、资产盘点 ZCPD、低值易耗品领用 YH、头程货件 HJ、退货退款 TK；主数据 物料 WL、供应商 GYS、客户 KH。

## 供应链管理

代码在 `modules/scm`，前端 `views/scm`、`components/scm`。本项目只暴露采购侧、销售出库 / 退货记录、客户 / 供应商、商品速查和进销存报表；销售订单、报价、价目表、促销、返利、请购询价招标、发货通知、门户等代码仍在模块中但没有菜单，不要在新功能中依赖它们。

| 功能 | 说明 |
| --- | --- |
| 供应商 / 客户 | 供应商维护供货价格（含税单价、税率、提前期、最小起订量、有效期、阶梯价：按采购数量取达到的最高一档；过期的价格不再带出；可查看采购价格历史），每个物料可设一个默认供应商，采购下单自动带出单价；客户有信用额度（销售出库前校验 应收余额 + 本单 不超过额度，客户详情显示信用占用 `/scm/customer/{id}/credit`，应收余额由财务通过 `framework/finance/PartnerBalanceProvider` 提供）、账期（决定应收应付的到期日）、价格等级与执行价。电商店铺新建时自动建立对应的客户（编码 `ST-店铺编码`，店铺改名同步客户名称），平台订单出库、应收都挂在它下面（见「跨境电商」）。**物流公司**：供应商资料可勾选「物流公司（承运商）」（`scm_supplier.logistics`，可填写营运路线 `routes`），采购入库本公司承担运费的承运商、出入库运费月结的承运商、电商物流渠道对应的供应商只列出物流公司（`PartnerSelect` 的 `carrier` 属性 → `GET /scm/supplier/carrier-options`，返回 `{ marked, options }`；还没有标记任何物流公司时回退到全部供应商并在下拉中提示去标记），供应商列表可按类型筛选、名称旁显示「物流公司」标签。物流公司复用供应商档案，应付、付款、对账、往来汇总与其他供应商相同 |
| 资料合并 | 同一客户（或供应商）建了多份资料时，在列表行操作「更多 → 合并到…」（按钮权限 `scm:customer:merge` / `scm:supplier:merge`，内置给采购员（供应商）和有删除权限的角色）选择被合并的资料（可多份，最多 20）和保留的资料，先预览影响范围（`POST /scm/{customer\|supplier}/merge/preview`，各类数据的数量及其中按规则合并 / 舍弃的重复行），确认后合并（`POST .../merge`，操作日志）。`ScmPartnerMergeService` 在一个事务中调用各模块的 `framework/ref/PartnerMergeHandler`（与 `ReferenceChecker` 相同，每个模块一个 `XxxPartnerMergeHandler` + `XxxMergeMapper.xml`，只改本模块的表）：供应链（订单、出入库单、草稿、供货价格、客户执行价、价格记忆）、仓库（寄售仓、出入库单和库存流水的往来单位及名称快照）、财务（应收应付、收付款、预收预付、冲账单、发票、其他收支、对冲单、供应商对账单、凭证分录的客户 / 供应商辅助核算，含已记账凭证）、电商（店铺对应的客户、物流渠道的供应商，`EcomPartnerMergeHandler`）、系统（附件、自定义字段）。`partner_id` 同时存放客户和供应商的表按种类区分，客户和供应商的 ID 会重复。规则：保留资料的属性（名称、信用额度、账期、价格等级、负责人等）不变；单据金额、币种、核销关系不变；客户执行价 / 供货价格同一物料以保留资料为准（被删除的供货价格是默认供应商时保留的设为默认，阶梯价一并删除），价格记忆合为一行；自定义字段保留资料已填写的优先。被合并的资料停用并记录 `merged_to`（列表显示「已合并」，不能再启用、再合并，变更记录中有「合并到」，之后没有引用时可删除）。合并后会有多个关联单位等不能自动处理的冲突拒绝合并。新增业务表引用客户 / 供应商时，在所属模块的 `XxxMergeMapper.xml` 中同时登记影响范围和迁移语句 |
| 客户与供应商关联 | 同一单位既是客户又是供应商时，在供应商资料中设置「关联客户」（`scm_supplier.customer_id`，一对一，唯一约束 `uk_supplier_customer`，修改时校验客户未被其他供应商关联、未被合并；删除客户时解除关联）。客户列表显示关联的供应商，供应商列表显示关联客户。关联后：应收列表、往来汇总、账龄、往来对账单可勾选「挂接应付」（见财务「应收应付」），客户详情显示关联供应商的应付和应收净额，可做「应收应付对冲」；应付查询不挂接 |
| 采购订单 | `scm_order`（`kind` = PURCHASE；销售出库直接开单生成的隐式订单 `kind` = SALES 也在这张表，见「直接开单」）。草稿 → 审核 → 部分完成 → 已完成，可反审核（未入库时）、关闭。价税合计 = 数量 × 含税单价，税额 = 价税合计 × 税率 / (100 + 税率)。**审批**：在流程中心发布流程标识为 `scm_purchase_order` 的流程后，「审核」改为发起审批（订单变为审批中），审批通过自动变为已审核，拒绝或撤回回到草稿；没有发布时直接审核；条件分支可使用变量 `amount`（价税合计）、`wholeDiscount`。**订单变更**：已审核、部分完成的订单通过变更单修改数量（不少于已完成）、单价、交期、整单优惠，删除未入库的明细、新增明细（已入库部分的金额不变）；审批（`scm_order_change`）通过后生效，订单版本加 1，变更记录保留新旧值。**多币种**：订单可选币种，汇率默认取「币种汇率」中订单日期所在月的汇率（可修改）。订单单价、金额为原币；入库单和应付单按订单汇率折算为本位币（成本、凭证、报表都按本位币），同时保留原币金额。外币应付按原币付款：往来按单据记账汇率冲销，与实付本位币的差额计入财务费用（汇兑损益）。**关闭时的尾差**（`ScmOrderCloseAdjuster`）：部分入库的行按订单口径结算，应得金额 = round2(行金额 × 已入库数量 / 订单数量)，与已入库金额的差额记入 `scm_order_item.close_adjust`，发布 `OrderCloseAdjustedEvent`，财务生成应付调整单（来源 `ORDER_ADJUST`），差额同时追加到该行最近一张采购入库单的实时库存成本（`StockCostService.addCost`）并计入月末成本核算；入库、关闭、变更生效都先锁定订单行（`ScmOrderMapper.selectStatusForUpdate`）串行执行 |
| 入库 / 出库 / 退货 | 共用 `scm_trade_doc`，按订单明细录入，可拆成多个库位、批次。回写订单明细的已完成 / 已退货数量用条件更新，不会超收超发（超收比例由业务参数 `scm.purchaseIn.overRate` / `scm.salesOut.overRate` 控制）；单价取订单。保存即审核（出入库、生成应收应付，记录审核人 `post_by` / 审核时间 `post_time`），审核后不能修改、删除，错误的单据通过退货冲回（没有反审核）。退货分两种：**退款**（默认）不影响订单状态、不再补发；勾选**补发 / 补收**时计入 `replenish_qty`，订单恢复相应的未完成数量。**分批入库的尾差**（`OrderLineAmounts`）：订单明细记录已出入库金额 `done_amount`、已退款金额 `return_amount` 和已消耗的分摊额 `done_share`；完成订单行的那一批取 订单行金额 − 已出入库金额，其余批次按 数量 × 单价，累计金额精确等于订单行金额；退货按 数量 × 单价（不超过剩余金额），退回全部实际完成数量时取剩余金额。平台订单出库生成的销售出库单、退货退款生成的销售退货单也在这里查看（来源为电商，`scm_trade_doc.source_no` 记录平台订单号） |
| 草稿与审核 | 业务参数「进销存单据先存草稿」（`scm.tradeDoc.draft`，默认关闭，前端可读）开启后，采购入库、采购退货、销售出库、销售退货（含直接开单）的表单底部为「保存草稿」「审核」。草稿单独存放在 `scm_trade_draft` / `scm_trade_draft_item`（`ScmTradeDraftService`，接口 `/scm/{kind}/drafts`），**不进入** `scm_trade_doc` 的各类查询（库存、订单执行、应收应付、成本、报表都不受影响），可修改、删除；保存时占用单据号，只校验结构，合计金额按订单单价 / 录入单价估算。**审核**（`POST /scm/{kind}/drafts/{id}/post`，权限 `scm:{kind}:post`；带请求体时先按其修改草稿，需同时有新增权限）在一个事务中先条件删除草稿（并发审核只有一个成功），再按草稿内容调用与保存即审核相同的 `ScmTradeDocService.post`（库存、信用额度等按审核时的数据校验，失败整体回滚、草稿不变），沿用草稿的单据号、制单人、制单部门，审核人为当前用户；直接开单的销售出库没有指定业务员时取客户负责人，没有时为草稿的制单人。开启后直接「保存并审核」（`POST /scm/{kind}`）也需要审核权限；关闭时保存即审核、只需新增权限，不能新建草稿，已有草稿仍可修改、审核、删除。列表页在开启或有草稿时显示「已审核」「草稿」页签（`?tab=draft` 直接打开）；首页待办对有审核权限的用户显示各类待审核的草稿数量。平台订单出库生成的出库单不经过草稿。移动作业的扫码收货在开启草稿且没有审核权限时保存为草稿；小程序的扫码收货、快速开单、快速入库在开启草稿时可「存草稿」，有审核权限的还可「保存并审核」，草稿可在小程序「单据草稿」中审核记账（见「小程序」）。权限：`scm:{purchaseIn,purchaseReturn,salesOut,salesReturn}:post`（内置角色中采购员、仓库管理员、会计有） |
| 直接开单 | 业务参数「允许直接开单」（`scm.directDoc.enabled`，默认开）开启时，销售出库、采购入库及退货可以不选订单：选往来单位、仓库、日期（销售出库可选业务员，默认客户负责人或本人），明细直接选商品、数量、含税单价（默认价取 `/scm/pricing/default`，可打开价格参考）、税率。`ScmTradeDocService.createDirect` 在同一事务中生成并直接审核**隐式订单**（`scm_order.source = DIRECT`，一行明细一行订单明细，`ScmOrderService.createDirect`），再按订单出入库，所以信用额度、超发、序列号批次、应收应付、成本、报表都与引用订单相同。隐式订单已全部完成，不能反审核、关闭、变更（`ScmOrderService.checkNotDirect`），也不能补发 / 补收。**退货**两种方式：引用原出入库单（前端选原单带出其订单明细，按原订单回写退货数量），或不引用原单直接退货（隐式订单的明细直接视为已全部出入库，只用于回写退货数量），库存按退货入库 / 出库，应收应付按退货金额冲减。参数关闭时必须引用订单。**平台订单出库**用的就是直接开单：客户为店铺对应的客户，明细单价 = 本行本位币金额 ÷ 物料数量、税率 0（见「跨境电商」）。出入库单（含仓库出入库单）列表的「仓库」列按明细的实际仓库显示，涉及多个仓库时显示「多仓（N）」、悬停查看（列表返回 `warehouseNames`），按仓库筛选匹配明细的实际仓库 |
| 销售出库明细仓库 | 业务参数「销售出库明细可选仓库」（`scm.salesOut.lineWarehouse`，默认开）开启时，销售出库每行可另选仓库（为空取表头仓库），`scm_trade_doc_item.warehouse_id` / `wms_stock_doc_item.warehouse_id` 只在与表头不同时保存。库存变动（`StockDocRules.toChanges`）、盘点冻结、库位校验（库位必须属于本行仓库）、库存流水（成本核算按流水的仓库）都按 `COALESCE(明细仓库, 表头仓库)`；出入库单与仓库单据的详情、打印有明细仓库时多一列仓库，按仓库筛选也匹配明细仓库。采购入库、退货只有表头仓库 |
| 税率与发票类型 | **默认税率**：业务参数「默认税率」（`scm.defaultTaxRate`，DECIMAL 0 ~ 100，默认 13，前端可读）：新建采购订单、出入库直接开单、订单变更新增行、供货价格等，明细或价格资料没有填写税率且没有其他来源时取它；供货价格、客户执行价、最近成交价带出的税率仍优先。后端读取统一经过 `ScmTaxRates`（`defaultRate`、`fallback(发票类型)`、`resolve`），前端 `components/scm/taxRate.js` 的 `useTaxRates()`，小程序快速开单读取同一参数。**发票类型**：业务字典「发票类型」`scm_invoice_kind`（每个租户一份，默认 增值税专票 13% / 9% / 6%、增值税普票 13% / 3% / 1%、不开票 0%，租户可在「业务字典」中自行增加），每个取值的**扩展值**是税率（`sys_dict_data.ext_value`，由 `ScmTaxRates` 声明的 `DictExtension` 定义，见「SaaS 多租户」）。采购订单、出入库直接开单（含草稿）的表头可选发票类型（`scm_order` / `scm_trade_draft` 的 `invoice_kind`，`DictLookup.check` 校验），选择后前端把明细税率统一调整为该税率，之后仍可逐行修改；后端在明细未填写税率时按 发票类型的税率 → 默认税率 兜底（`ScmOrderAssembler`）。明细表的税率列头有「统一设置税率」（`TaxRateTitle`）。平台订单出库生成的出库单税率为 0（跨境订单的平台税费在订单金额中单列） |
| 整单优惠 / 抹零 | 采购订单、直接开单的出入库及退货（记在隐式订单上）可填写**整单优惠**（含税，`whole_discount`，抹零也用它；表单合计区的「抹零」可一键抹去分、角分或个位，差额累加到优惠）。`WholeDiscounts.apply` 按行金额比例分摊到各行（`Allocations.allocate`，最大余数法：每行优惠非负、不超过原额，合计等于优惠），**直接保存行金额**（分摊后的价税合计精确等于 原合计 − 优惠），单价 = 行金额 / 数量（4 位小数），原价记入 `orig_price`；分摊额记入订单明细 `discount_share`。**分摊只用于内部计算（部分出入库、退货、毛利、采购成本），不改变价格体系**：订单、出入库单的明细、打印显示**优惠前的单价和金额**（出入库明细记录 `scm_trade_doc_item.gross_price`（本位币）和本行分摊额 `discount_share`），整单优惠只在合计处体现（出入库单记录本单分摊的优惠 `scm_trade_doc.discount_amount`，退货单为「原单优惠分摊」，`OrderLineAmounts.returnShare`）；价格记忆、价格参考按优惠前单价。退货按扣除整单优惠后的成交价退款。**采购入库的订单优惠**（界面名称「订单优惠」）：明细单价始终是订单 / 供应商送货单上的优惠前单价；引用订单时表单合计区默认带出本次按订单计算的优惠（最后一批为订单剩余的优惠），可按供应商实际给的优惠修改（`TradeDocRequest.orderDiscount`，含税、订单币种，不能为负、不能超过本单优惠前价税合计），后端按各行优惠前金额比例重新分摊（`ScmTradeDocService.applyOrderDiscount`，`WholeDiscounts.allocate`），改写本单各行金额、税额、分摊额，应付、实时库存成本、月末成本核算、入库凭证都按修改后的金额，差额记入 `scm_trade_doc.discount_adjust`；无订单的小额采购用直接开单的整单优惠。应收应付、毛利、采购成本（行不含税金额）随行金额变化（进销存报表、经营分析的销售毛利列出 货款 − 整单优惠 = 净额，明细可把整单优惠作为底部调整行，见「进销存报表」） |
| 价格 | **价格列**：物料有零售价、批发价1–8（`wms_material.retail_price` / `wholesale_price1-8`，含税、基本单位、本位币）和品牌（业务字典 `wms_material_brand`）；「物料管理 → 价格列设置」（`wms_price_level`，按租户，新租户由 `WmsTenantInitializer` 初始化，默认启用零售价、批发价1–3）可改名、停用，停用的列在物料表单、列表、导入导出、客户价格等级选择中隐藏，已填写的值保留（`WmsPriceLevelService`，`GET /wms/price-level` 登录即可读取）。**客户价格等级**（`scm_customer.price_level`，0 零售价、1–8 批发价）和**客户执行价**（`scm_customer_price`，客户 × 物料，在客户列表「执行价」中维护），支持 Excel 导入导出（客户列表工具栏「执行价 → 导入 / 导出」处理全部客户，单个客户的「执行价」抽屉中可导入导出该客户；导入按 客户编码 × 物料编码 新增或更新，任何一行出错整批不导入，`POST /scm/customer-price/import`、`GET /scm/customer-price/export`，权限同客户的 edit / list）。**开单默认价** `GET /scm/pricing/default?kind=SALES\\|PURCHASE&partnerId=&materialIds=&qtys=&date=`（`ScmPricingService`，**按行返回**，同一物料多行不同数量时按各行数量分别匹配供货阶梯价）：销售 客户执行价 → 客户价格等级价 → 零售价 → 最近售价，采购 供货价格（阶梯价）→ 最近进价 → 参考成本价，停用的价格列不参与，返回来源 `PriceSource`；直接开单据此带出单价并在单价下方显示来源。**价格记忆**（`scm_price_memory`，`ScmPriceMemoryService` 监听 `TradeDocConfirmedEvent` 同事务登记）：销售出库、采购入库确认后按 往来单位 × 物料 原子更新最新日期 / 价格、最低价及日期、最高价及日期，价格取优惠前单价 `gross_price`；退货和单价为 0 的行不登记。**价格参考**（`GET /scm/pricing/reference`，前端 `components/scm/PriceReference.vue`，明细的单价下方「价格参考」打开，可点选价格填入）：销售历史、进货历史、进货数量（按供应商汇总）、供商对比、客户对比（价格记忆），可按往来单位编号 / 名称、日期范围筛选；没有销售查看权限（`scm:salesOut:list`）时不返回销售历史、客户对比，没有采购查看权限（`scm:purchase:list` / `scm:purchaseIn:list`）时不返回进货历史、进货数量、供商对比；出入库历史按制单人部门 + 制单人做数据权限；供商 / 客户对比有「全部数据」权限时取价格记忆，否则按看得到的出入库单计算（`ScmPricingMapper.selectTradeCompare`） |
| 商品速查 | 「销售出库 → 商品速查」（`scm/quickLookup`，`scm:quickLookup:list`，与小程序共用接口）给销售和管理人员报价用：按名称、规格、编码、条码、拼音首字母、去掉分隔符的缩写搜索（规则同物料下拉，`WmsMaterialService.options`），每行显示可用库存（全部仓库，库存 − 冻结）和用户选择的**一种**价格；「查询价格」可选 参考进货价（物料参考成本价）、库存均价（移动加权成本）、最新进价、最新售价（最近一次采购入库 / 销售出库的优惠前单价，`ScmPricingMapper.selectLatestPrices`）、零售价、批发价1–8（只列启用的价格列）或不显示价格（枚举 `QuickPrice`），选择保存在个人设置 `quickLookup`（`/profile/settings/quickLookup`，`{ price }`，Web 与小程序共用，没有保存过按最新售价）。**价格按权限在后端过滤**（`ScmQuickLookupService.allowed`，不只是前端隐藏，规则与价格参考一致、不另设按钮）：进货类（参考进货价、最新进价、进价历史）需要 `scm:purchase:list` / `scm:purchaseIn:list`，库存均价需要「查看成本金额」`wms:stock:cost`，售价类（最新售价、售价历史）需要 `scm:salesOut:list`；选择了没有权限或已停用的价格时不返回价格（`priceDenied`），只显示数量；`GET /scm/quick-lookup/price-options` 返回可选项和当前用户能否查看。内置角色中采购员只能看进货类，总经理、仓库管理员全部可看，普通用户（只读）按其查看权限。**联查**：每行有商品图片时显示主图缩略图（`imageUrl`），点击商品看全部商品图片（`POST /wms/material/images/urls`，公开文件地址，登录即可读取），点击库存看各仓库 / 库位 / 批次（`/scm/quick-lookup/{id}/stock`，成本按 `wms:stock:cost`；有库存查询权限 `wms:stock:list` 时弹窗底部有「经营历史（进销存）」，以子页打开与库存查询、物料资料相同的经营历史 `components/wms/StockHistory.vue`，与小程序一致），点击价格看**历史参考**（`/scm/quick-lookup/{id}/summary?kind=SALES\|PURCHASE`：最近 3 次、系统最新价、最高价、最低价，同价取最近一次）；**更多交易历史**（`/scm/quick-lookup/{id}/trades`，分页：日期范围、单位编号 / 名称 / 电话筛选）；**更多内容**打开价格参考。历史与最新价都只统计优惠前单价大于 0 的行，按出入库单的数据权限统计 |
| 补货建议（采购） | 「采购 → 补货建议」（`ScmReorderService`，`scm:reorder:list`）按再订货点：设置了再订货点的物料，预计库存 = 可用库存 + 采购在途 − 未出库的销售订单，不高于再订货点时建议补货 max(再订货量, 再订货点 + 安全库存 − 预计库存)，按默认供应商的最小起订量取整；定时任务「补货提醒」（`ScmReorderJob`）每天提醒采购人员。电商平台仓按销量的补货另见「跨境电商 → 补货建议」 |
| 进销存报表 | 「供应链 → 进销存报表」（代码在 ecom 模块 `EcomJxcService` / `EcomJxcAnalysisService` / `EcomJxcMapper.xml`，接口 `/ecom/jxc/*`，前端 `views/jxc`、`components/jxc`，权限沿用 `bi:jxc:*`）。实时汇总出入库单，按出入库单的制单人部门 + 制单人做数据权限，日期范围必填（默认本月，销售 / 进货 / 商品分析不超过 366 天，经营状况、RFM 不超过 731 天）。**口径**：金额为本位币，销售额 / 进货额为不含税（价税合计 − 税额），另列价税合计；净额 = 出库（入库）− 退货；销售成本取实时库存成本（数量 × 该单据出库时的实际成本单价，按 `wms_doc_id` 关联库存流水：销售出库为出库时的移动加权平均价，销售退货为原出库成本），没有实时成本的历史单据取所在月份的成本核算单价、再取参考成本价，并标出按参考成本计算的行数；财务「毛利分析」按月末核算单价（用于记账），两者可能不同；明细行的仓库为空时取表头仓库，业务员取订单的 `salesman_id`。**金额口径**（单据是存放成本、销售金额、毛利的基本单元）：出库（入库）货款 − 退货货款 = **货款**（整单优惠前，不含税）；货款 − **整单优惠**（不含税：行上含税的分摊额 `discount_share` 按行税率折算、每行舍入到分，各层合计都由行累加）= **净额**（销售收入 / 进货金额，与记账一致）；销售：**销售金额** = 净额 − 本公司承担运费 − 收款折让 / 抹零 − 坏账核销，**毛利** = 销售金额 − 成本，毛利率 = 毛利 ÷ 销售金额（客户代垫运费不影响毛利；运费、折让、坏账在利润表中分别计入销售费用、财务费用、营业外支出，利润表的毛利 = 净额 − 成本，所以两者不同，页面说明中写明）；进货：扣折让后净进货额 = 净额 − 付款折让（参考）。字段：`goodsAmount`、`discount`（`discountTaxed` 为含税）、`netAmount`、`freight`、`settleDiscount`、`badDebt`、`salesAmount`、`cost`、`profit`、`margin`，进货 `netAfterDiscount`（`JxcViews.SummaryRow`，汇总行、单据行、明细行同名）；运费、折让、坏账按单据归属、按行金额比例分摊，所以按类别、品牌、商品汇总时只含所属明细的部分。**销售报表**按类别、品牌、区域（客户的区域，业务字典 `scm_region`）、客户、业务员、商品、日、月汇总（出库 / 退货 / 净数量，出库货款、退货货款、货款、整单优惠、净额、本公司运费、收款折让、坏账核销、销售金额、价税合计、成本、毛利、毛利率、均价、单据数，最多 1000 行，合计为全部），**进货报表**按类别、品牌、供货商、商品、日、月；汇总行有两种穿透（操作列的【单据】【商品明细】图标，`jxc.js` 的 `drillActions`）：**商品明细**（`/ecom/jxc/{sales,purchase}/detail`，`components/jxc/JxcDetail.vue`）列出出入库明细；**单据**（`/ecom/jxc/{sales,purchase}/docs`，`JxcDocs.vue`）列出该汇总项下的出入库单 / 退货单，每张一行，金额为该单中属于汇总项的明细合计（与明细同一取数、筛选条件和数据权限，退货为负数，已扣除整单优惠），返回全部单据的合计 `summary`（= 汇总行），点击单据在新的子页打开该单的明细（明细接口加 `docId`），操作列可打开单据详情。点击汇总行的默认穿透：按类别、品牌、商品汇总时到商品明细，按客户 / 供货商、区域、业务员、日、月汇总时到单据列表（`drillsToLines`）；经营状况的员工销售、客户分布和客户 RFM 同样提供两种穿透；商品分析按商品，只穿透商品明细。`dim` + `key` 由后端转换为筛选条件，键为空表示「未设置」，分页；明细、单据列表都可导出（最多 5000 行，带合计行，明细另带调整行），明细中点击单据号打开出入库单详情（`TradeDocDetail`）。**明细的调整项显示方式**（参数 `adjustMode`，枚举 `fin/model/AdjustMode`，前端 `composables/useAdjustMode` 记在本机，销售、进货报表和经营分析的明细共用）：**汇总到底部**（`BOTTOM`，默认）——明细行为优惠前的单价（`gross_price`）、价税合计和货款，销售金额 = 货款、毛利 = 货款 − 成本，行上不分摊调整项；接口另返回 `adjustments`（`fin/dto/AdjustRow`，按 `AdjustItem` 的顺序：整单优惠、本公司承担运费、收款 / 付款折让 / 抹零、坏账核销，只列出有金额的类别；金额为负、成本 0、毛利 = 金额，退货方向相反），取自同一条件的合计（`selectTotal`）；**分摊到各行**（`ALLOCATE`）——整单优惠、运费、折让、坏账按行分摊，销售金额 = 净额 − 运费 − 折让 − 坏账。两种方式下明细行 + 调整行的合计相同，都等于接口返回的 `summary`。**经营状况**：按月的销售金额与毛利、资金流（收付款单 + 预收预付款，需要「全部数据」权限，否则不显示）、员工销售、客户分布（前 10 + 其他），可穿透到销售明细。**资产状况**（需要「全部数据」）：可选**截至日期**（`GET /ecom/jxc/assets?asOf=`，不传为今天，不能晚于今天；页面提供今天 / 上月末 / 上年末快捷选项），业务日期晚于截至日的单据都不计入：现金 / 银行科目截至日的凭证余额（取 `FinCashierService.daily`，含未记账凭证；截至日已生效、还没有生成凭证的收付款返回 `unvouchered` 并在页面提示）；库存金额 = 截至日的库存流水成本累计（`wms_stock_flow.cost_amount`，流水日期取单据业务日期），以当前库存 × 最新单位成本为基准减去截至日之后的流水，用到近似成本流水（`cost_estimated = 1`）时返回 `inventoryEstimated` 并提示「近似」，不含供应商寄售仓，按仓库 / 类别；应收应付 = 单据日期不晚于截至日的应收应付单金额 − 截至日（含）之前的核销（含折让、预收预付冲抵、坏账核销）；逾期 = 到期日早于截至日，往来余额前 10 名同样按截至日；预收预付 = 截至日之前收付的金额 − 截至日之前的冲抵；净资产 = 资金 + 库存 + 应收 + 预付 − 应付 − 预收。截至今天的结果与各模块当前的余额一致（`JxcReportTests.assetsAsOf` 验证）。**口径说明**：销售额 / 进货额取出入库单的行金额，已含整单优惠的分摊；收付款时的折让 / 抹零不改变出入库单金额，销售报表列出「收款折让」并从销售金额中扣除（口径同财务「经营分析」），进货报表另列「付款折让」「扣折让后净进货额」（只作参考，不冲减存货成本）；冲账单、订单关闭尾差等只调整应收应付，不计入销售 / 进货报表，只体现在资产状况的应收应付中。平台订单出库生成的出库单客户为店铺客户，按店铺汇总的销售、利润请看「电商 → 利润分析」（扣除平台费用、退款、广告），进销存报表中它们与其他销售出库同一口径。**商品分析**：畅销（按净销量 / 销售额 / 毛利排序）、滞销（有库存且期间净销量不超过阈值，默认 0，显示最近销售日期）、积压（期间有销售且可销天数 = 库存 ÷ 日均销量超过阈值，默认 90 天）、缺货（可用库存低于安全库存，缺口 = 安全库存 − 可用，并列出在途采购）、周转（按数量：周转次数 = 净销量 ÷ ((期初 + 期末) ÷ 2)）。**客户 RFM**：期间有销售出库的客户，R = 最近订货距今天数、F = 每月订货次数（出库单数 ÷ 统计月数，月数 = 天数 ÷ 30.4375）、M = 平均每次订货金额（不含税净销售额 ÷ 出库单数）。高低判断有两种方式（`RfmMode`）：**固定阈值**（默认，30 天、1 次 / 月、1000 元 / 次）和**平均分**（R、F、M 各按五分位打 1–5 分，不低于全体平均分为高），按高低组合分为八类（`RfmSegment`）。计算在 scm 模块的 `RfmCalculator`，参数为业务参数 `scm.rfm.mode` / `recencyDays` / `frequency` / `monetary`（`ScmRfmRules`，按租户）；查询页面的分群参数条（`components/jxc/RfmSettingsBar.vue`）可临时修改并立即重新计算，有 `sys:bizRule:edit` 权限时可「保存为默认」。汇总、明细、商品分析、RFM 都可导出 Excel（前端 `writeExcel`）。权限 `bi:jxc:sales`、`bi:jxc:purchase`、`bi:jxc:business`、`bi:jxc:asset`、`bi:jxc:goods`、`bi:jxc:rfm`（菜单 966 / 370–375，功能模块 `JXC_REPORT`）；打开单据详情还需要对应出入库单的查看权限 |

权限：采购订单 `scm:purchase:list`、`:add`、`:edit`、`:remove`、`:approve`（审核 / 撤回 / 反审核）、`:close`、`:change`（变更单）；入库出库 `scm:{purchaseIn,purchaseReturn,salesOut,salesReturn}:list`、`:add`、`:post`（草稿审核）；`scm:{supplier,customer}:list/add/edit/remove/merge`（供货价格随供应商的 edit 权限，客户执行价及其导出 / 导入随客户的 list / edit 权限）；补货建议 `scm:reorder:list`；商品速查 `scm:quickLookup:list`；进销存报表 `bi:jxc:sales/purchase/business/asset/goods/rfm`。订单、出入库单按制单人部门 + 制单人做数据权限。

## 跨境电商

代码在 `modules/ecom`（Gradle 模块 `lemon-modules/lemon-ecom`，依赖 fin、scm、wms），前端 `views/ecom`、`api/ecom`、`components/ecom`（`StoreSelect`、`ChannelSelect` 等），语言包 `locales/<语言>/ecom.js`、`ecomOrder.js`、`ecomReport.js`。电商功能分布在顶部的四个模块和两个原有模块中（页面地址统一为 `/ecom/<页面>`，模块只是导航上的归类，移动菜单不改地址）：

| 模块（菜单 ID） | 侧边栏分组 |
|---|---|
| 商品管理（19，`/product`） | 商品资料（本地商品 `/wms/material`、在线商品、SKU 配对、透明计划）、刊登定价（刊登中心、模板、自动调价、A+ 页面等）、产品开发 |
| 订单管理（20，`/order`） | 订单处理（平台订单、包裹打单、扫描发货、物流跟踪、野莓供货单）、售后客服（退货退款、售后工单、买家消息、评价管理、回复模板）、订单设置 |
| 运营管理（23，`/ops`） | 店铺管理（平台店铺、渠道接入、店铺授权、亚马逊通知）、广告管理、运营监控（ASIN 监控、促销、运营目标与绩效）、数据分析（电商看板、利润分析、销量统计 / 预测、商品分析、流量转化） |
| 物流管理（22，`/logistics`） | 头程物流（发货计划、头程货件、物流渠道、FBA 入库计划、物料报关信息、报关单据、出口退税测算、货代询价）、FBA（含多渠道配送）、海外仓 |
| 供应链（5，`/scm`） | 补货采购（补货建议、采购计划、采购订单 / 入库 / 退货）、1688 采购、批发销售、往来单位、进销存报表 |
| 财务管理（7，`/fin`） | 平台结算（平台结算、回款对账、费用映射、税务、VAT 发票）及原有财务分组 |

电商看板同时是登录后的首页（有 `ecom:dashboard:list` 权限时）。顶部导航显示模块全名，不再去掉「管理」后缀。进销存报表（`ecom/jxc`，接口 `/ecom/jxc/*`）也在这个模块中，菜单在「供应链」下，见「供应链管理 → 进销存报表」。

设计上电商模块不另建一套库存和往来：**店铺对应一个客户**，平台订单出库就是一张销售出库单（直接开单），退货入库就是销售退货单，头程货件就是一张在途调拨单，平台结算生成的是收款单；库存、成本、应收、凭证都由 wms / scm / fin 原有机制处理，电商模块只负责平台侧的数据（店铺、SKU 映射、平台订单与费用、结算、广告、平台库存）和利润口径。金额分两层：订单 / 店铺币种的原币金额照原样保存，本位币金额另存一列（`total_base`、`net_base` 等），汇率按日期所在月取「币种汇率」（`fin_exchange_rate`，经 `framework/finance/ExchangeRateProvider`），没有汇率时报错（`ecom.error.exchangeRateMissing`），不在代码里写默认汇率；成本、物流成本、利润、报表金额都是本位币。

| 功能 | 说明 |
| --- | --- |
| 平台店铺 | `ecom_store`：编码、名称、平台（枚举 `EcomPlatform`，系统字典 `ecom_platform`：亚马逊、速卖通、eBay、Shopee、Lazada、Shopify、TikTok Shop、Temu、沃尔玛、Ozon、美客多、野莓 Wildberries、其他）、站点（业务字典 `ecom_marketplace`，如 US / DE / JP）、结算币种（`fin_currency`，不存在时提示先在「币种汇率」中添加）、时区、默认发货仓（自发货订单出库、头程货件调出）、平台仓（FBA / 平台海外仓，就是一个 `wms_warehouse`，平台配送订单从它出库、头程货件调入它，不能与默认发货仓相同）、预估佣金率（%，默认 15，结算回写实际费用前按它估算利润）、补货周期（天，默认 30）与安全天数（默认 15）、负责人（用户）、平台卖家 ID、渠道授权（JSON，必须是对象，调用接口时缺少平台需要的键提示 `ecom.error.credentialMissing`；由 `connector/CredentialCipher` 用 AES-256-GCM 加密保存为 `enc:` 开头的密文，密钥取 `lemon.jwt.secret` 经 SHA-256；**只写不读**：列表、详情只返回 `hasCredentials`，保存时为空表示不修改，`DELETE /ecom/store/{id}/credentials` 清除；更换 JWT 密钥后已保存的授权无法解密，需要重新填写）、最近同步时间、状态。**新建店铺自动建立对应的客户**（`scm_customer`，编码 `ST-店铺编码`，`EcomStoreService.CUSTOMER_CODE_PREFIX`，已有同编码客户时直接关联），销售出库和应收都挂在它下面；店铺改名同步客户名称。有在线商品或订单的店铺不能删除（`ecom.error.storeHasData`），只能停用；停用的店铺不能导入 / 同步订单。「测试授权」（`POST /ecom/store/{id}/test`）用保存的授权调一次平台接口，「同步」（`POST /ecom/store/{id}/sync`）手工同步订单，都需要 `ecom:store:sync`。店铺下拉 `GET /ecom/store/options` 登录即可访问 |
| 在线商品 | `ecom_listing`：店铺 × 平台 SKU（卖家 SKU）唯一（`ecom.error.listingSkuExists`），平台商品 ID（ASIN / Item ID）、父商品 ID、标题、变体属性、售价（店铺币种）、配送方式（`FulfillmentType`：PLATFORM 平台仓配送 / SELLER 自发货）、平台可售数量、状态（`ListingStatus`：在售 / 下架 / 信息不完整 / 已删除）、图片、链接；**映射本地物料** `material_id`（必须是启用的物料，多规格款式本身不能映射，要映射到具体的 SKU，`ecom.error.materialIsTemplate`）和**多件装数量** `pack_qty`（一个平台 SKU 对应的物料数量，默认 1；订单的物料数量 = 件数 × pack_qty）。`PUT /ecom/listing/{id}/map` 只改映射。**Excel 导入**（`POST /ecom/listing/import`，`ImportRequest<EcomListing>` + `ImportExecutor`，与其他主数据导入相同，`ecom:listing:import`）：按 店铺编码 + 平台 SKU 新增或更新（物料按编码匹配），任何一行出错整批不导入并列出出错的行。订单导入 / 同步时按 店铺 + SKU 在这里匹配物料，未匹配的订单为「异常」，补映射后在订单上「重新匹配」 |
| 平台订单 | `ecom_order` / `ecom_order_item`。**来源**：① Excel 导入（`POST /ecom/order/import`，`OrderImportRow`，一行一个订单行：店铺编码、平台订单号、下单 / 付款时间、平台状态、配送方式、买家与收件信息、币种、商品金额 / 运费 / 税费 / 优惠（订单级）、平台订单行 ID、平台 SKU、件数、单价、行金额等；同一 店铺 + 平台订单号 的多行合并为一张订单，已存在的订单号整单跳过，其他行错误整批不导入并列出）；② 渠道接口同步（`EcomSyncService` → `ConnectorRegistry` 按店铺平台取 `ChannelConnector`，拉取最近更新的订单后按同样规则写入，返回 `SyncResult`；没有授权的店铺提示只能手工导入，没有实现接口的平台提示 `connectorUnsupported`）；定时任务 `ecom.orderSync`（`EcomOrderSyncJob`，默认每 30 分钟，按租户逐个执行）同步所有启用且配置了授权的店铺，也可在店铺上手工「同步」。写入时：买家实付 `total_amount` = 商品 + 运费 + 税 − 优惠；汇率取下单日所在月（`rateOf`），`total_base` = 实付 × 汇率；佣金 `platform_fee` 先按店铺佣金率估算（`fee_actual = 0`，结算确认后改为实际值）；明细按 店铺 + SKU 匹配在线商品得到 `material_id` 和 `material_qty`（件数 × 多件装），有未匹配的 SKU 时处理状态为「异常」并记录原因。**两个状态**：平台状态 `EcomOrderStatus`（待付款 / 待发货 / 已发货 / 已取消 / 已退款，由导入 / 同步带入，退满后为已退款）和处理状态 `EcomLocalStatus`（待处理 → 已出库 → 已发货；取消 / 退款的为已关闭；SKU 未匹配、库存不足等为异常，处理后可重新出库）。**出库**（`POST /ecom/order/outbound`，`OutboundRequest`：订单 ID 列表 + 可选仓库，`ecom:order:outbound`）：待付款、已取消 / 已退款的订单不能出库；仓库按配送方式取（`FulfillmentType.PLATFORM` 从店铺的平台仓，没有设置时报错；`SELLER` 从店铺默认发货仓；也可指定），按直接开单生成销售出库单（`ScmTradeDocService.create`，`orderId` 为空 + 客户 = 店铺客户，明细物料 = 映射的物料、数量 = `material_qty`、单价 = 本行本位币金额 ÷ 物料数量（4 位小数）、税率 0，库位 / 批次等按直接开单的规则处理），记录 `trade_doc_id` / `trade_doc_no` / `warehouse_id`，商品成本 `cost_amount` 取出库单的计价流水（`StockCostService.docCosts`，即出库时的移动加权成本，按行记入 `ecom_order_item.cost`）；平台配送订单的物流成本 `shipping_cost` = Σ 各物料最近一次已发运货件的单件头程成本 `unit_landed` × 物料数量（`landedCost`）；平台状态已是「已发货」的订单（FBA 订单通常如此）出库后处理状态直接为已发货。**批量出库每张订单一个事务**（`TransactionTemplate`），失败的订单处理状态记为异常、`exception` 记原因，接口返回 `{订单 ID: 失败原因}`。**重新匹配**（`POST /ecom/order/{id}/rematch`）：补好 SKU 映射后重算明细物料，匹配齐后回到待处理。**发货**（`POST /ecom/order/{id}/ship`，`ShipRequest`：承运商、运单号、可选物流渠道 + 重量，`ecom:order:ship`）：只有已出库的订单可发货（`ecom.error.orderNotOutbound`）；选了渠道和重量时按渠道费率试算运费作为物流成本（自发货），也可直接填写运费；记录 `ship_time`，处理状态与平台状态都改为已发货，重算利润；事务提交后调用平台接口回传发货（`ChannelConnector.confirmShipment`，没有授权或平台接口不支持回传时跳过，失败只记日志不影响发货）。**取消**（`POST /ecom/order/{id}/cancel`）只允许未出库的订单（已出库的提示走退货退款），平台状态改为已取消、处理状态已关闭。**编辑**（`PUT /ecom/order/{id}`，`OrderEditRequest`）只能改收件信息、配送方式、备注等，不改金额。**利润（本位币）** = `total_base` − (佣金 + 配送费 + 其他费用 + 退款) × 汇率 − 商品成本 − 物流成本，每次出库、发货、退款、结算回写后重算。订单返回 `feeActual`，列表据此显示费用是否已结算。列表可按店铺、平台状态、处理状态、国家、日期、平台订单号 / 买家 / 运单号筛选，`?localStatus=`、`?overdue=true`（承诺发货截止已过且未发货）由首页待办带入。数据权限按制单人部门 + 制单人（`EcomConstants.ORDER_RULE`：`dept_id` / `create_by`；同步的订单 `create_by` 为空，有「全部数据」权限的人可见） |
| 渠道接口 | `connector/ChannelConnector`（SPI）：`platform()`、`fetchOrders(store, credentials, since)`（按最近更新时间拉取订单，转为 `OrderDraft`）、`supportsShipmentConfirm()` / `confirmShipment`（回传发货，可选，默认不支持）、`test`（测试授权，默认拉取最近一天的订单）；`ConnectorRegistry` 收集全部实现，按 `EcomPlatform` 查找；`StoreCredentials` 是解密后的授权键值，`HttpJson` 封装 JDK HttpClient 的 JSON 请求。已有实现：`AmazonSpConnector`（Selling Partner API：LWA 刷新令牌换取访问令牌后调用 Orders API v0 的 getOrders / getOrderItems，发货回传 confirmShipment；授权信息 region（NA / EU / FE）、marketplaceId、clientId、clientSecret、refreshToken；getOrders 限速约每分钟 1 次，同步间隔不要过短）、`AliExpressConnector`（速卖通开放平台新网关 `api-sg.aliexpress.com`，协议在 `AliExpressApi`：HMAC-SHA256 签名、毫秒时间戳、OAuth 授权并自动刷新令牌；旧的淘宝网关已下线，店铺仍填写旧地址时自动改用新网关；aliexpress.trade.seller.orderlist.get 分「进行中」「已结束」两段拉取，aliexpress.trade.new.redefining.findorderbyid 取明细，aliexpress.solution.order.fulfill 回传发货；授权信息 appKey、appSecret）。**两者都按平台公开文档实现，尚未用真实卖家账号联调**，接入时请先在自己的店铺上验证；接口错误统一转为 `ecom.error.connector*`。接口调用不放在数据库事务中：同步先拉取再逐单写入，发货回传在事务提交后执行。新增平台：在 `EcomPlatform` 和字典 `ecom_platform` 登记，实现 `ChannelConnector` 并注册为 Bean，前端店铺表单按平台提示授权字段 |
| 退货退款 | `ecom_return` / `ecom_return_item`，单号规则 `TK`（`EcomDocNos.RETURN`）。类型 `ReturnType`：**仅退款**（不退货）/ **退货退款**（货物退回仓库后退款，只有已出库的订单可以）；原因为业务字典 `ecom_return_reason`（运输破损、送达太迟、质量问题、其他，租户可扩展，`DictLookup.check`）；币种、汇率取订单；明细按订单行填写退回件数（不能超过订单行的可退数量 = 件数 − 已退，`ecom.error.returnQtyExceeds`）和本行退款金额，表头退款金额默认为明细合计、可修改。状态 `EcomReturnStatus`：待处理 →（退货退款）已入库 → 已退款；仅退款直接从待处理退款；可关闭（取消）。**退货入库**（`POST /ecom/return/{id}/receive`，`ecom:return:receive`）：按订单的出库单生成销售退货单（引用出库单对应的隐式订单明细，数量按多件装折算为物料数量，退回仓库为 `ReturnRequest.warehouseId`），库存增加、生成红字应收，退货单的成本按原出库成本冲减订单的 `cost_amount`（`ScmStockCosts`），记录 `trade_doc_id` / `trade_doc_no`。**登记退款**（`POST /ecom/return/{id}/refund`，`ecom:return:refund`）：订单的 `refund_amount` 累加本单退款金额并重算利润，退款累计达到买家实付时平台状态改为已退款；记录 `refund_time`。待处理的单可「关闭」（`POST /ecom/return/{id}/close`），待处理 / 已关闭的可删除。数据权限 `EcomConstants.RETURN_RULE` |
| 头程货件 | `ecom_inbound` / `ecom_inbound_item`，单号规则 `HJ`（`EcomDocNos.INBOUND`）。店铺、平台货件号（FBA Shipment ID）、调出仓（本地仓）→ 调入仓（平台仓 / 海外仓，两者不能相同）、物流渠道（可选）、承运商、运单号、发运 / 预计到达 / 签收日期、箱数、毛重（kg）、体积（m³）、头程运费 / 关税 / 其他费用（本位币），明细为物料（可带平台 SKU）和数量。状态 `InboundStatus`：草稿 →（审批中）→ 已发运 → 已签收，草稿可取消。**提交发运**（`POST /ecom/inbound/{id}/submit`，`ecom:inbound:ship`）：接入审批 `ApprovalFlow("ecom_inbound", "ecom_inbound:")`，流程变量 `amount`（费用合计）、`totalQty`（数量合计）、`storeName`（店铺），发布了该标识的流程时先进入审批中、通过后发运，未发布时直接发运；**发运**调用 `WmsStockDocService.createConfirmed(TRANSFER, 在途)` 生成并确认一张在途调拨单（库存从本地仓调出、处于在途，单据号记在 `transfer_doc_id` / `transfer_doc_no`，来源单号为货件号），同时计算**单件头程成本** `unit_landed` 写到每行：头程费用（运费 + 关税 + 其他费用）按货件的分摊方式 `cost_alloc`（`InboundCostAlloc`）分到各行——按数量（默认）、按重量 / 体积（取「FBA 费用核查 → 商品尺寸」的单件重量、尺寸 × 件数，缺少尺寸时报错并列出 SKU）、按货值（物料参考成本 × 数量）。**签收**（`POST /ecom/inbound/{id}/receive`，可填收货日期，`ecom:inbound:receive`）调用调拨收货（`WmsStockDocService.receive`），平台仓库存增加，明细 `received_qty` 更新。**补录费用**（`PUT /ecom/inbound/{id}/costs`）：已发运 / 已签收后仍可修改承运商、运单、箱数 / 重量 / 体积和运费、关税、其他费用，重新计算各行的 `unit_landed`（之后出库的平台配送订单按新值取物流成本，已出库的不回溯）。取消审批中的货件时撤销流程实例（`approvalSupport.cancelIfRunning`）。平台配送订单出库时按**先进先出的批次**取头程成本（`LandedCost.fifo`）：平台仓现有库存由最近签收的货件组成，先出最早的一批，从现有库存倒推，不受期初、盘点、移除影响；该仓库没有签收过货件时取店铺最近一次货件的 `unit_landed`。数据权限 `EcomConstants.INBOUND_RULE`。头程运费 / 关税本身不生成应付：按货代开票在「采购入库运费」或「其他收支 / 应付」中登记 |
| 物流渠道 | `ecom_logistics_channel`：编码、名称、物流商 / 货代、运输方式（业务字典 `ecom_transport_mode`：空运、海运、铁路、卡航、专线小包、国际快递）、对应的供应商（结算运费，只列物流公司）、参考时效（最短 / 最长天数）、状态；费率 `ecom_logistics_rate` = 目的国家 / 地区代码（`*` 为通用）× 重量段（下限含、上限不含，为空不限），运费 = 固定费 `base_fee` + 每公斤 `per_kg` × 重量（本位币）。**运费试算** `GET /ecom/logistics/estimate?country=&weight=`（登录即可）对每条启用的渠道取精确国家的费率、没有时取通用费率，返回各渠道的运费和时效（`LogisticsEstimate`），平台订单发货、头程货件选渠道时调用。`init.sql` 预置示例渠道：美国空派（AIR-US，10–15 天）、美国海派（SEA-US，35–45 天）、国际快递（EXPRESS，5–8 天）及其费率，和示例平台仓「美国 FBA 仓」（FBA-US）。权限 `ecom:logistics:list/add/edit/remove`，前端 `views/ecom/logistics`（`FreightEstimate.vue` 试算） |
| 平台结算 | `ecom_settlement` / `ecom_settlement_item`。**导入结算报告**（`POST /ecom/settlement/import`，`SettlementImportRow`，一行一笔：店铺编码、结算编号、周期起止、币种、入账日期、类型、原始类型、平台订单号、平台 SKU、金额、说明）：类型 `SettlementItemType`（订单收入 ORDER、退款 REFUND、平台佣金 COMMISSION、配送费 FULFILLMENT、月度仓储费 STORAGE、长期仓储费 LONG_STORAGE、移除 / 弃置费 REMOVAL、退货处理费 RETURN_FEE、入库配置费 INBOUND_FEE、订阅费 SUBSCRIPTION、促销费 PROMOTION、优惠券 COUPON、秒杀费 DEAL、广告费 AD、赔偿 REIMBURSEMENT（正数）、预留 / 释放 RESERVE、平台代收代缴税 MARKETPLACE_TAX、其他 OTHER、调整 ADJUSTMENT；收入为正、费用为负）可以不填，改填平台报告中的**原始类型名**（`raw_type`，如 `FBAPerUnitFulfillmentFee`），按「费用映射」识别（见「利润与财务」），识别不了的整批报错；按 店铺 + 结算编号 合并为一张结算单，结算编号已导入过的拒绝（`ecom.error.settlementExists`）；汇总订单收入 / 退款 / 佣金 / 配送费 / 仓储费（含长期仓储费）/ 广告费 / 其他（其余细分类型）/ 调整（含预留、代收代缴税）/ 净额，按结算周期结束日所在月的汇率折算 `net_base`。导入时同时**分摊不挂订单的费用**（`ecom_fee_allocation`）并按净额生成一条**未到账**的回款记录（`ecom_payout`，净额为正时）。**确认**（`POST /ecom/settlement/{id}/confirm?accountId=`，`ecom:settlement:confirm`，`EcomSettlementService.confirm`）：先按当前订单重新分摊不挂订单的费用，再按 平台订单号 + 类型（`SettlementItemType.orderFeeColumn`）把佣金、配送费、退款、退货处理费、其他费用回写订单（`EcomOrderService.applySettlementFees`，费用为负数记为正数，退佣 / 赔偿等正数冲减，`fee_actual = 1`）并重算利润，订单收入、广告费、预留、代收代缴税不回写；传入收款账户（现金 / 银行末级科目）时按结算净额生成收款单（`FinSettlementService.create`，客户 = 店铺客户，净额必须为正、客户必须有未核销的应收）：按单据日期先到期先核销店铺客户的未核销应收单，**平台费用（订单收入 + 退款 − 净额，本位币）先确认为费用**：按凭证科目设置「电商平台费用」（`AccountRole.PLATFORM_FEE`，维度为结算明细类型 `ecom_settlement_item_type`，佣金、配送费、仓储费、广告费、退货处理费等可分别设置，默认销售费用 6601）取科目，每个科目生成一张红字应收（来源 `PLATFORM_FEE`，日期为结算周期结束日，该期间已结账时为当天；`EcomSettlementFees`，凭证 借 费用科目 / 贷 应收账款），收款单只按净额收款、用这些红字应收冲抵（不再作为收款折让计入财务费用；电商利润分析的口径不变），净额超过未核销应收的部分「转为预收」；收款单 ID 记在 `fin_settlement_id`，已匹配到账的回款随即生成差额凭证。不传账户时只回写费用，收款另行在财务中登记。状态 `SettlementStatus`：已导入 → 已确认；未确认的可删除（已登记到账的不能删除，`ecom.error.payout.settlementMatched`），分摊结果与未到账记录一并删除。详情显示原始类型和费用分摊结果（`GET /{id}/allocations`），可改为按销量 / 按销售额重新分摊（`POST /{id}/allocate?method=`，`ecom:settlement:allocate`，记在 `alloc_method`） |
| 广告数据 | `ecom_ad_daily`：店铺 × 日期 × 广告活动 × 平台 SKU（唯一，重复导入覆盖），曝光、点击、花费（店铺币种）、广告销售额、广告订单数。**导入广告报告**（`POST /ecom/ad/import`，`AdImportRow`，`ecom:ad:import`）；汇总（`GET /ecom/ad/summary`）按店铺 / 活动 / SKU：ACOS = 花费 ÷ 广告销售额、点击率 = 点击 ÷ 曝光、单次点击成本 = 花费 ÷ 点击。利润分析按店铺 / SKU 扣除广告花费（按店铺币种、统计截止日所在月的汇率折算本位币） |
| 平台仓库存 | `ecom_platform_stock`：店铺 × 平台 SKU 只保留最近一次导入（可售、入库中、预留、不可售、快照日期）。**导入平台库存报告**（`POST /ecom/platform-stock/import`，`PlatformStockImportRow`，`ecom:platformStock:import`）后，列表把平台可售数量与系统平台仓库存（映射物料在店铺平台仓的库存 ÷ 多件装）并列显示差异，便于核对 FBA / 海外仓的盘亏盘盈 |
| 补货建议 | `EcomReplenishService` 实时计算，分两段（`ecom:replenish:list`，页面 `views/ecom/replenish` 用「平台仓补货 / 本地仓采购」切换）。**日均销量**：最近 7 / 14 / 30 / 60 天销量的日均按权重加权（参数 `w7`、`w14`、`w30`、`w60`，`ReplenishWeights`，全部为空取默认 7 天 × 0.5 + 30 天 × 0.5，页面可选预设或自定义）× 系数，设置了手工日均时取手工日均；**排除断货日**（销量预测参数中开启时，默认开启）：各期间销量 = 非断货日的销量 ÷ 非断货天数 × 期间天数、不低于原销量（快照在日终记录，卖完最后一件的那天也是断货日；`StockoutCalc.excludeStockout`，断货日取库存快照，见「数据分析」），行上返回 `stockoutDays`（加权用到的最长期间内的断货天数）与排除前的 `rawWeightedDaily`，页面在日均下方标出「排除断货 N 天」。**平台仓补货**（`GET /ecom/replenish`，店铺 × 在售在线商品，平台 SKU 件数）：平台仓库存 = 平台仓库存 ÷ 多件装；头程在途 = 已发运未签收的货件（显示最早预计到达）；可售天数 = (平台仓库存 + 头程在途) ÷ 日均；建议补货 = 日均 × (补货周期 + 安全天数) − 平台仓库存 − 头程在途（向上取整，不为负）；**共用库存**：同一物料在同一平台仓有多个在线商品时（多个站点共用一个仓、一个物料多个平台 SKU），库存与在途按日均销量分给各行（都没有销量时平均分），`sharedQty` 为共用总数，避免每行都按全部库存计算而少补货；带条件查询时也按全部共用的商品分摊。级别 `ReplenishLevel`：可售天数不超过补货周期为紧急，不超过补货周期 + 安全天数为预警，日均为 0 为充足。**本地仓采购**（`GET /ecom/replenish/purchase`，物料，汇总全部启用店铺）：建议采购 = 各店铺平台仓建议（折算为物料）+ 本地仓安全库存（日均 × 采购周期 + 物料安全库存）− 本地仓库存（启用店铺的默认发货仓，不含平台仓）− 采购在途（已审核、部分入库的采购订单未入库数量），不足默认供应商最小起订量时按起订量；采购周期取物料级补货设置 → 默认供应商的提前期（`scm_supplier_price.lead_days`）→ 店铺补货周期（多个店铺取最长）；本地可用天数 = (本地仓库存 + 采购在途 − 平台仓建议) ÷ 日均，不超过采购周期为紧急。**组合商品**按 `EcomBundleService.componentsOf` 折算：平台仓 / 本地仓库存、头程在途为各组件 数量 ÷ 用量 的最小值，本地仓采购把组合 SKU 的建议、日均按用量计入各组件物料。**补货设置**（`ecom_replenish_setting`，`GET / PUT /ecom/replenish/setting`，按钮权限 `ecom:replenish:setting`）：在线商品级或物料级的补货周期、安全天数、采购周期（物料级）、手工日均、系数、不补货，为空的项不覆盖，按 在线商品级 → 物料级 → 店铺设置 取值；全部清空保存即删除。**在途构成** `GET /ecom/replenish/transit?materialId=`（采购订单、头程货件）。勾选平台仓补货「生成发货计划」调用 `POST /ecom/shipment-plan/from-replenish`，勾选本地仓采购「生成采购计划」见「采购计划」。电商看板和首页待办显示紧急补货 SKU 数（默认加权） |
| 采购计划 | 「库存与物流 → 采购计划」（`ecom_purchase_plan` / `ecom_purchase_plan_item`，`EcomPurchasePlanService`，单据编号 `CJ`（`EcomPurchaseDocNos`），按制单人部门 + 制单人做数据权限）。由本地仓采购建议勾选生成（`POST /ecom/purchase-plan/from-replenish`，后端按同样的加权参数重新计算，一个物料一行，带出默认供应商、单价（`ScmPricingService.defaults`：供应商价格 / 阶梯价 → 最近进价 → 参考成本）、税率、到货日期 = 今天 + 采购周期、各店铺的需求构成 `demand`，收货仓默认取需求店铺中最多的发货仓），也可手工新建。草稿可调整数量、供应商、单价、税率、到货日期 → 审核（`:approve`，未生成订单时可反审核）→ 生成采购订单（`POST /{id}/orders`，`:order`）：还没有下单（或订单已被删除）的明细按供应商拆单，调用 `ScmOrderService.createDraft` 生成草稿采购订单（来源 `OrderSource.PURCHASE_PLAN`，明细交货日期取到货日期，订单交货日期取最早的），回写订单号，计划变为已下单；采购订单入库后明细的已到货数量取订单明细的已入库数量。已审核、已下单的计划可关闭。权限 `ecom:purchasePlan:list/add/edit/remove/approve/order` |
| 电商看板与利润分析 | `EcomReportService` / `EcomProfitService`，接口 `/ecom/report/*`，金额均为本位币。**看板**（`ecom:dashboard:list`）：`overview`（今日 / 本月的订单数与销售额、退款、平台费用、商品成本、物流成本，待处理 / 异常 / 逾期未发货的订单数，在途货件数，紧急补货 SKU 数；**本月利润**取利润报表订单口径的合计，即订单利润再扣除广告花费和不挂订单费用的分摊）、`trend`（按天的订单数、销售额、利润，利润同样扣除当天的广告花费和费用分摊）。**利润报表**（`ecom:report:list`）：`profit`（`?basis=ORDER|SETTLEMENT&dimension=…`，多维、两种口径，见「利润与财务」）；原有的 `store` 按店铺、`sku` 按平台 SKU、`country` 按收件国家汇总仍保留（看板、AI 问数使用；订单级的费用、退款、税额、物流成本按本行金额占比分摊到 SKU，费用含退货处理费，利润扣除税额），`fees` 结算费用构成（按 `SettlementItemType` 汇总已导入结算单的各项费用）。前端 `views/ecom/dashboard`、`views/ecom/profit`（维度标签页 + 口径切换 + 费用构成，导出 Excel）。看板的关键指标、实时销量、排行与待处理事项见「数据分析 → 电商看板」。首页待办（`EcomTodoProvider`）：待处理订单、异常订单、逾期未发货、在途货件、待处理退货退款，链接带筛选参数 |

**AI 与平台能力**：AI 问数工具 `ecom_sales_profit`（`ecom/ai/EcomSalesTool`，权限 `ecom:report:list`，按店铺 / SKU / 国家汇总销售与利润，复用 `EcomReportService`）和 `ecom_replenish_suggestions`（`EcomReplenishTool`，`ecom:replenish:list`，补货建议）。单据编号规则 `EcomDocNos`：头程货件 `HJ`、退货退款 `TK`。引用检查 `EcomReferenceChecker` + `EcomRefMapper.xml`：物料（在线商品、订单明细、货件明细）、仓库（店铺的默认仓 / 平台仓、货件、订单、退货）、客户（店铺）、供应商（物流渠道）、用户（店铺负责人）被电商引用时不能删除；客户 / 供应商合并 `EcomPartnerMergeHandler`（店铺的客户、物流渠道的供应商）。首页待办 `EcomTodoProvider`，定时任务 `EcomOrderSyncJob`。

**权限**：`ecom:store:list/add/edit/remove/sync`、`ecom:listing:list/add/edit/remove/import`、`ecom:order:list/import/edit/outbound/ship/cancel`（重新匹配沿用 `outbound`）、`ecom:return:list/add/receive/refund/remove`（关闭沿用 `add`）、`ecom:inbound:list/add/edit/remove/ship/receive`（补录费用、取消沿用 `edit`）、`ecom:platformStock:list/import`、`ecom:replenish:list/setting`、`ecom:purchasePlan:list/add/edit/remove/approve/order`、`ecom:logistics:list/add/edit/remove`、`ecom:settlement:list/import/confirm/remove`、`ecom:ad:list/import/remove`、`ecom:dashboard:list`、`ecom:report:list`；进销存报表沿用 `bi:jxc:*`。内置角色：电商运营拥有店铺、在线商品、订单、退货退款、头程货件、平台仓库存、补货建议、物流渠道、平台结算、广告的操作权限和看板；仓库管理员有订单出库、头程货件发运与签收；总经理有看板与利润分析；会计可查看平台结算。功能模块 `SysFeatureCatalog.Key.ECOM`（菜单 17，依赖库存、销售记录、应收应付），行业模板「跨境电商卖家」「国内电商卖家」包含它。

**设计要点**：

- 平台 SKU 与物料解耦在在线商品上：同一物料可以在多个店铺、以不同 SKU 和多件装销售；订单只记平台 SKU，出库时才换成物料，所以映射改错可以「重新匹配」。
- 出库、退货、结算都复用供应链和财务的单据和校验（信用额度、过期批次、序列号、期间锁、核销折让、转预收），电商模块不直接写 wms / scm / fin 的表；电商报表在本模块 XML 中只读关联它们的表。
- 费用分两阶段：出库时按店铺佣金率估算（`fee_actual = 0`），结算确认后用平台实际的佣金 / 配送费 / 退款覆盖（`fee_actual = 1`），利润随之重算；看板和利润分析不区分估算与实际，订单列表按 `feeActual` 标出是否已结算。
- 平台配送（FBA）订单的物流成本不是尾程运费（平台收配送费，在佣金 / 配送费中体现），而是把头程成本分摊到每件商品；自发货订单的物流成本是发货时按渠道费率试算或填写的运费。
- 渠道接口、大模型等外部调用都不在事务中；批量出库、定时同步逐条处理、每条一个事务，一条失败不影响其他；同步按「店铺 + 平台订单号」幂等，重复拉取不会重复入库。
- 集成测试 `lemon-admin/src/test/java/com/lemon/erp/modules/ecom/EcomTests.java`：订单全流程（店铺建客户、在线商品与 SKU 唯一、导入与重复跳过、汇率折算与佣金估算、异常订单与重新匹配、出库成本与利润、发货运费试算与回传、取消限制、退货入库与退款、结算导入 / 确认 / 收款核销）、头程货件与平台配送订单（审批、在途调拨、签收、单件头程成本分摊到订单物流成本）、运费试算与物流渠道；进销存报表 `JxcReportTests`、`MarginAdjustReportTests`。

### 订单作业

自发货订单的日常处理在系统中完成，平台配送订单和简单情况仍可直接「出库 → 发货」。

| 环节 | 说明 |
| --- | --- |
| 处理状态 | `EcomLocalStatus`：待审核 PENDING → 待打单 AUDITED（已生成包裹）/ 缺货 OUT_OF_STOCK → 待发货 LABELED（已取运单号）→ 已发货 SHIPPED；拆分后只发出一部分为部分发货 PARTIAL；另有已挂起 ON_HOLD（记录挂起前状态，取消挂起后恢复）、异常 EXCEPTION（SKU 未映射等）、已关闭 CLOSED；已出库 OUTBOUND 用于不经包裹直接出库的订单。订单页按状态分标签页并显示数量 |
| 审单规则 | `ecom_order_rule`（页面「订单规则」）：按优先级逐条匹配，条件（店铺、平台、配送方式、收件国家、平台 SKU / 物料、本位币金额区间、重量区间）留空不限；动作：发货仓、物流渠道、截单时间取第一条设置了它的规则，任一条要求人工审核就挂起，否则有规则要求自动审核时自动审核，「命中后停止」不再往下匹配。订单写入后在同一事务中执行，也可对选中订单「重新应用规则」（会释放由规则挂起的订单，人工挂起的不释放） |
| 审核与库存 | 审核时按发货仓可用量（空闲库存 − 其他未发货包裹已占用）检查，够则生成包裹进入待打单，不够进入缺货；补货后「重新检查库存」。挂起、已取消 / 退款的订单不能打单或发货；平台取消已打单的订单时自动挂起并写明原因 |
| 包裹 | `ecom_package` / `ecom_package_item`（单号前缀 PK）：一个包裹对应一个或多个订单的部分或全部行、一个仓库、一个物流渠道、运单号与面单。**合并**：同店铺、同收件地址、都待打单的订单合成一个包裹；**拆分**：按行和件数分到多个包裹，各自检查库存。发货时包裹里每个订单各自生成销售出库，成本记到订单，运费按订单金额分摊到物流成本；订单全部发完后回传平台（每个平台订单回传同一运单号）；拆成多个包裹的订单在支持部分发货的平台上按包裹回传，见「订单增强」 |
| 物流商对接 | `ecom/carrier` 包的 `CarrierConnector`（与平台连接器分开）：下单取号、取面单 PDF、取消、查轨迹，声明授权字段和正式 / 测试地址，由 `CarrierRegistry` 管理。物流渠道上选择对接物流商并填写加密授权、环境与自定义地址；已实现 **4PX 递四方**（`open.4px.com`，测试 `open-test.4px.com`，MD5 签名）和 **云途 YunExpress**（`oms.api.yunexpress.com`，测试 `omsapi.uat.yunexpress.com`，Basic 认证），均按公开文档实现、待真实账号联调。下单接口都要求客户单号（包裹号）唯一，超时后重新申请前先按包裹号查询（`CarrierConnector.findOrder`），已下单的直接取回运单号。没对接的渠道手工填写运单号。面单保存在附件目录 `ecom-label/yyyy/MM/` |
| 批量打单与发货 | 页面「包裹打单」：批量申请运单号、合并打印面单（OpenPDF 合并）、打印拣货单（按仓库分组、按库位区域 → 拣货顺序 → 编码汇总，模板 `ecom.pickList`）、批量发货；页面「扫描发货」：扫运单号确认发货。订单详情可「重新回传发货」（`POST /ecom/order/{id}/ship-confirm`） |

接口：`/ecom/order` 的 `status-counts`、`audit`、`recheck`、`apply-rules`、`hold` / `unhold`、`merge`、`{id}/split`、`{id}/ship-confirm`；`/ecom/package`（分页、申请运单 `{id}/label` / `labels`、面单文件、`pick-list`、`ship`、`scan`、`{id}/cancel`、`{id}/track`）；`/ecom/order-rule`；`/ecom/logistics/carriers`。权限 `ecom:orderRule:*`、`ecom:order:audit`、`ecom:order:merge`、`ecom:package:label`、`ecom:package:ship`。测试 `EcomOrderOpsTests`、`CarrierConnectorTests`（本地 HttpServer 模拟物流商）。

已知限制：重量规则依赖订单上的预估重量（物料没有重量字段，利润预估在没有预估重量时按历史包裹的单件重量估算）。部分发货回传、多包裹退货见下一节「订单增强」。

### 订单一致性规则

修改订单、包裹、退款相关代码时遵守：

- **加锁与事务**：修改订单状态、金额前先 `EcomOrderService.lock(id)`（事务中的第一个读取），涉及包裹时先锁订单、后锁包裹（`EcomPackageService.lockPackage`）；事务用 `EcomTx` 或 `@Transactional(isolation = READ_COMMITTED)`，默认的可重复读在等到锁之后仍读旧快照。按库存分配包裹前 `StockReservationService.lockMaterials` 锁定物料。
- **发货渠道互斥**：海外仓出库、多渠道配送都先锁定包裹、登记占用（`PUSHING` / `SUBMITTING`）并提交，再调用外部接口；登记前检查对方渠道（`McfPackageGuard.check`、`OwhPackageGuard.checkReroute`），推送失败的海外仓出库单结果可能不明，要先取消。海外仓出库在发出请求前先记 `unconfirmed`，只有服务商明确拒绝且查询不到时才清除；未确认时 `OwhPackageGuard.occupied` 拦截包裹的取消、改仓、拆合。推送与取消都先用条件更新占用（`push_token`），完成时按标识回写，占用超过 10 分钟才能被接手；被接手后才返回受理的单号记入 `late_order_no` 待核对，不改写新操作。连接器的 `findOutbound(ctx, refNo, since)` 只有服务商明确没有该单（或已作废）才返回 null，业务拒绝、繁忙、分页没有查完的都要抛错。
- **唯一标识的占用**：流水号（`ecom_payout.ref_key`）、调汇期间（`fin_fx_revaluation`）等由唯一约束保证，冲突按重复处理。唯一标识直接写到最终的记录上，不要在同一事务中先插入再转移到另一行，MySQL 会与等待者死锁。
- **回传目标**：修改在线商品的平台 SKU、商品 ID、父商品 ID、附加 ID 的入口都用 `EcomListingSyncService.targetChanged` 判断，变化时清空上次回传数量；推送结果按完整目标回写。
- **预览后执行**：批量改价 / 改库存、海外仓调账等先预览再执行的，执行时带回预览的目标摘要和数值，后端核对不一致就不执行；计算、推送、记录用同一次读取的数据。
- **订单金额缺失**：平台没有返回金额时连接器留空，不写 0；`EcomOrderService.keepUnpriced` 沿用已保存的金额，明确的 0 才按 0 更新。
- **平台状态变化**（`EcomOrderService.syncStatus`）：取消 / 退款时货没有出库的释放包裹并关闭，已打单或已推送海外仓的挂起；已出库的不能再发货；已发货的取消保留「已发货」并在订单上提示登记退货（取消的订单不计入报表）。平台恢复时重新打开，本系统人工取消的除外。已发货不回退为待发货。付款后重新执行审单规则。
- **退款**：订单退款金额 = max（已登记的退货退款单合计，已确认结算单的退款合计），两个来源不相加。未关闭的退货退款单合计不超过买家实付；仅退款不占用可退件数。全额退款时货没有出库的订单停止发货。退货入库同时冲减订单和订单行的成本。
- **可售数**（回传平台）：空闲库存 − 未发货包裹占用 − 已下单未分配包裹的自发货订单需求，按仓库统计全部店铺（`EcomPackageService.sellable`），再 ÷ 多件装 − 店铺保留数量。
- **结算回写**：订单费用取全部已确认结算单的累计，结算币种与订单不同时按汇率折为订单币种；结算单先于订单导入的，订单写入时补回写并删除分摊结果。一张结算单只能有一种币种；按映射识别为订单收入、金额为负的行按退款处理。
- **订单级运费、税**：平台只给订单级金额时分摊到订单行，行合计等于买家实付。
- **平台修改订单行**：未处理的订单按平台行 ID 增删行、重新匹配物料并重算金额；已生成包裹 / 已出库的不改，挂起（已出库的写入异常说明）并提示。平台没有返回行、全部行没有金额、行没有 ID 时不当成取消。
- **买家申请取消**：连接器每次同步填写 `OrderDraft.cancelRequested`（原因 `cancelRequestReason`），未发货的订单挂起；同一次申请人工取消挂起后不重复挂起，变回 false 时自动恢复。
- **合并付款**：行 ID 在平台内唯一的平台（`EcomOrderService.GLOBAL_LINE_ID`，目前为 eBay），新订单包含旧待付款订单的全部行时关闭旧订单。
- **超长内容**：姓名、电话、地址、标题等按列长度截断并记日志，订单号、SKU、行 ID 不截断。
- **库存回传失败**：连接器覆盖 `ChannelConnector.pushInventoryBatch` 返回失败的 SKU（`InventoryPushResult`），其余记水位；没有覆盖、整批抛异常的由框架对半拆分重试。授权失效、限流、网络错误仍抛异常，停止本店铺的回传。
- **配送方式**：未处理的订单按平台更新 `fulfillment` 并重新执行审单规则，已生成包裹的改为平台仓配送时挂起；在本系统人工改过的不覆盖（按处理记录识别）。
- **接口令牌**：连接器在 `ensureToken` 中用 `ctx.refreshToken(valid, refresh)` 刷新：先占用数据库锁（`ecom_token_lock`，带到期时间，不占用事务），再读取数据库最新授权，已被别人刷新的直接使用。`updateCredentials` 只传变化的字段，在独立短事务中锁定店铺行、合并保存（`EcomCredentialStores`）；手里的刷新令牌已不是最新的不保存。广告授权、1688 授权同样处理。
- **回传发货的扩展**：`combinedShipment()` 为 true 时合并包裹中的全部订单一次提交，`wholeLineShipment()` 为 true 时同一行拆到多个包裹的订单等全部发完一次提交，都调用 `confirmShipments(ctx, List<ChannelShipment>)`；默认逐单、逐包裹。平台拆成多个包裹时返回 `ShipmentResult.platformManaged(List<Parcel>)`，运单号按订单行写回包裹。
- **回传发货的重试**（`EcomShipRetryService`，任务 `ecom.shipRetry`）：网络错误、限流、平台故障和 `ShipmentResult.retryLater` 按 5 分钟到 8 小时退避重试 5 次；授权失效、平台明确拒绝的不重试。停止重试时在订单上提示人工处理。
- **没有登录用户**：定时任务写入时 `SecurityUtils.getLoginUser()` 会抛出异常，先用 `getUserIdOrNull()` 判断。

### 订单增强

对照店小秘 / 马帮的订单处理补齐的能力，代码在 `service/EcomOrder*Service`、`EcomTrackService`、`EcomPartialShipService`、`EcomReturnAllocator`、`carrier/TrackStatusNormalizer`、`carrier/SeventeenTrackClient`，
接口 `EcomOrderEnhanceController`（`/ecom/order/*`）、`/ecom/order-tag`、`/ecom/buyer-blacklist`、`/ecom/remote-area`、`/ecom/track`；前端 `views/ecom/order`（`ManualOrderDrawer`、`ResendModal`、`TagModal`、`AssignModal`、`AddressModal`、`BlacklistModal`、`OrderEnhancePanel`）、
`views/ecom/order-tag`、`buyer-blacklist`、`order-track`、`remote-area`，语言包 `locales/<语言>/ecomOrd.js`。菜单在「订单与售后」下：订单标签 530、买家黑名单 531、物流跟踪 532、偏远地区 533（按钮 5300–5342）。

| 功能 | 说明 |
| --- | --- |
| 订单类型 | `ecom_order.order_type`（`EcomOrderType`，字典 `ecom_order_type`）：平台订单 PLATFORM、手工订单 MANUAL、补发单 RESEND；列表可按类型筛选，订单号下方显示类型与标签。手工订单、补发单发货不回传平台（`EcomSyncService` 与按包裹回传都会跳过） |
| 手工建单 | `POST /ecom/order/manual`：选店铺（客户、币种、汇率按店铺）、买家、收件地址、商品（平台 SKU 按店铺的在线商品映射到物料），订单号留空生成 `MO + 时间`；写入后与平台订单一样执行审单规则、地址校验、利润预估 |
| 补发 / 重发 | `POST /ecom/order/{id}/resend`：选择补发的行与件数（不超过原件数），订单号 = 原订单号-RS 序号，金额 0（不计收入），单价保留原订单零售价（面单申报价值），可关联退货退款单、改寄新地址。售后工单「补发」也生成同样的补发单并关联工单（`source_ticket_id`）。补发单的出库成本 + 运费在原订单上汇总为「售后成本」（`GET /ecom/order/{id}/resends`），补发单自身利润为负，利润报表不重复计算 |
| 标签与备注 | `ecom_order_tag` / `ecom_order_tag_link`：名称唯一、颜色，订单列表批量打标 / 去标、按标签筛选，删除标签同时去掉订单上的标签；审单规则新增动作「打标签」（`tag_ids`，多条规则命中时合并）。内部备注 `ecom_order_note` 保留历史（备注人、时间），订单的备注为最新一条 |
| 地址校验 | `EcomAddressValidator`（纯计算）：错误（不通过）——国家代码、收件人 / 地址 / 城市 / 邮编缺失（不用邮编的国家除外）、邮编不符合该国格式（约 40 个国家的规则）、PO Box / Packstation / 军邮、电话格式；提示——偏远地区（`ecom_remote_area` 邮编段，初始化了美国阿拉斯加 / 夏威夷 / 波多黎各、澳大利亚北领地、英国离岛）、缺州 / 省、缺电话、平台没有返回地址（亚马逊无 RDT 时只提示）。结果写在订单 `address_issue` / `address_invalid` / `remote_area`；**审核时**地址不通过进入异常并写明原因（「订单作业设置」可关闭），在订单里修改地址（`PUT /ecom/order/{id}/address` 或原有的修改收件信息）后自动重新校验、回到待审核 |
| 买家黑名单 | `ecom_buyer_blacklist`：按买家 ID（订单的买家账号）/ 邮箱 / 地址（订单「地址 + 邮编」包含它）/ 电话（后几位相同，兼容国家区号）匹配，规范化后比较，可限定店铺。订单写入（执行审单规则时）或审核时**新命中**即挂起并写明命中的条目、累计命中次数；人工取消挂起后不再重复挂起。订单详情可「拉黑买家」 |
| 审单规则新条件 | 在原规则引擎上扩展（`EcomOrderRuleService.evaluate(..., Facts)`）：预估利润率低于 X%、命中黑名单、地址校验不通过、偏远地区；与原条件同时满足才命中 |
| 利润预估 | `EcomOrderCheckService.estimate`：运费按订单的物流渠道（没有时取费率最低的渠道）和重量（预估重量，没有时按只含一种物料的历史包裹算单件重量）试算；平台费用 = 佣金（店铺佣金率估算或结算回写）+ 配送费 + 其他 + 税；商品成本 = 物料参考成本 × 数量；写入 `est_*`。订单写入、审核、修改地址 / 重量、批量指定渠道时重算，列表显示预估利润与利润率 |
| 物流轨迹 | `CarrierConnector.trackInfo` 返回归一状态（默认按最新轨迹描述判断，云途按 PackageState），没有对接物流商或查不到时用 17TRACK（API v2.2，`17token` 认证，未注册的运单号先注册），状态归一为 `EcomTrackStatus`（暂无轨迹 / 已揽收 / 运输中 / 到达待取 / 已签收 / 异常 / 退回，`TrackStatusNormalizer` 含多语言关键词）。定时任务 `ecom.trackPull`（每 2 小时）拉取发货 60 天内未签收的包裹，时间线存 `ecom_package_track`，包裹上记录汇总与预警：超时未上网（发货后 N 小时没有轨迹）、运输超时（上网后 N 天未签收或 N 天没有更新）、轨迹异常。页面「物流跟踪」按状态 / 预警分标签页，订单详情显示各包裹的时间线 |
| 订单作业设置 | `ecom_order_setting`（每个租户一行）：审核前地址校验开关、17TRACK 密钥（`CredentialCipher` 加密，只写不读）与自定义地址、预警时限，页面「物流跟踪 → 跟踪设置」 |
| 部分发货回传 | 多包裹订单每个包裹发货后发布 `EcomPartialShipService.PackageShippedEvent`（提交后处理）：连接器 `partialShipment()` 为 true 的平台（亚马逊、eBay、Shopify、TikTok Shop、Walmart、Temu）按包裹内的行和件数、包裹的运单号回传（亚马逊 `packageReferenceId` 用包裹号），结果记在包裹 `ship_confirm` / `ship_confirm_msg`，失败可在包裹上重新回传（`POST /ecom/package/{id}/ship-confirm`）；其他平台全部发完后整单回传一次。订单全部包裹发完才为已发货 |
| 多包裹退货 | `EcomReturnAllocator`：退货行可指定包裹（`ecom_return_item.package_id`），入库时按包裹的发货单分别生成销售退货（单号都记在 `ecom_return.trade_doc_nos`），不指定的按发货顺序分配并扣除已入库的退货；部分发货的订单也可以退货退款 |
| 批量操作 | 订单列表各标签页：批量审核、批量指定发货仓 / 物流渠道（`POST /ecom/order/assign`，待打单订单的渠道同时改到包裹上，改仓时重新检查库存）、批量打标 / 去标；导出按当前筛选（含标签、类型、地址问题、预估利润列，前端分页取数，每页 500） |

演示数据：`EcomOrderEnhanceDemo`（order 140）生成订单标签与按规则自动打标、买家黑名单与命中挂起的订单、地址异常订单、手工订单（含拆两个包裹的部分发货）、补发单（关联退货）、内部备注、全部演示订单的利润预估，以及已发货包裹的各状态轨迹（含超时未上网、运输超时、异常）。
测试：`EcomOrderEnhanceTests`（手工单与补发成本、标签与备注、地址校验与黑名单挂起、利润率规则与批量指定渠道、本地 HttpServer 模拟 17TRACK 的轨迹归一与预警、eBay 连接器指向本地模拟服务验证部分发货回传、多包裹按包裹退货），单元测试 `TrackStatusNormalizerTest`、`EcomAddressValidatorTest`。
需用真实账号核对：17TRACK 的错误码与限速、4PX 轨迹节点代码、云途 PackageState 取值、各平台部分发货接口对行数量的要求（TikTok Shop 的行 ID 按件）。

### 商品体系

| 功能 | 说明 |
| --- | --- |
| 组合商品 | 在线商品的组成方式 `compose_type`：单品（物料 × 多件装数量）或组合（`ecom_bundle_item`：多个物料 × 每件用量，`EcomBundleService.componentsOf` 返回在线商品 → 组成物料）。订单匹配时把组合行展开写入 `ecom_order_item_part`（之后再改组成不影响已匹配订单），收入按「用量 × 参考成本」比例分摊；库存检查、包裹（每个组件一行，只有第一行计入已分配件数）、拣货、出库成本、头程分摊、退货（按组成比例退回）都按组件处理；库存回传可售 = 各组件 ⌊空闲库存 ÷ 用量⌋ 的最小值 − 保留数量；补货建议把组合的库存与在途折算成套数、把建议量按用量计入组件采购 |
| SPU / 变体 | 在线商品可切换 SPU 视图（按父商品 `parent_item_id` 分组，展开看变体）；「按款式映射」：选本地多规格款式，按变体属性或 SKU 编码规则把其下 SKU 批量配对（先预览） |
| SKU 配对 | 页面「SKU 配对」（`/ecom/sku-pairing`）：未配对的平台 SKU 列表带推荐物料（编码相同 / 去掉前后缀相同 / 标题相似），一键确认；按物料查看它在各店铺、各平台的平台 SKU，可解除配对；Excel 导入配对（店铺编码、平台 SKU、物料编码、数量）；配对后可重新匹配异常订单。接口 `/ecom/pairing/*` |
| 发货计划 | 页面「发货计划」（`ecom_shipment_plan`，单号前缀 FP）：店铺、目标平台仓、SKU 与计划数量，草稿 → 已确认 → 已生成货件；可由补货建议勾选生成（`POST /ecom/shipment-plan/from-replenish`），确认后「生成货件」可拆成多个头程货件，货件取消或删除后计划回到已确认 |
| 装箱与标签 | 头程货件的装箱（`ecom_inbound_box` / `_item`：箱号、尺寸、重量、每箱 SKU 件数，保存后汇总箱数、毛重、体积）；打印装箱单（`ecom.packingList`）、箱唛（`ecom.cartonLabel`）；在线商品的 FNSKU 字段与 FNSKU 标签（Code128，`utils/labels.js` 的 `label.fnsku`） |

权限 `ecom:pairing:*`、`ecom:shipmentPlan:*`、`ecom:inbound:box`。测试 `EcomCatalogTests`（组合商品全流程、按款式映射、配对推荐与导入、发货计划与装箱）、`EcomPurchasePlanTests`（两段补货建议、补货设置、组合折算、采购计划生成采购订单与到货回写）。

### 刊登与定价

代码在 `modules/ecom/publish`（Mapper 在子包 `publish.mapper`，由 `PublishMapperConfig` 单独扫描；XML 在 `mapper/ecom/publish/`），前端 `views/ecom/publish`、`publish-template`、`price-template`、`price-change`、`repricer`、`competitor-price`，`api/ecom/publish.js`，语言包 `locales/<语言>/ecomPublish.js`。菜单在「店铺与商品」分组下（ID 500–505），在线商品页面多选后「批量改价 / 改库存」（`listing/BatchPriceModal.vue`）。

| 功能 | 说明 |
| --- | --- |
| 刊登中心 | `ecom_publish_draft`（草稿：来源物料，多规格款式即 SPU、变体为其下启用的 SKU；主内容标题、五点描述、描述、图片、品牌、条码类型、UPC 豁免与说明）→ 按店铺拆成 `ecom_publish_item`（每店一份可单独修改的内容：标题、五点、描述、图片、品牌、条码、平台类目与属性、刊登模板、价格模板、配送方式、运费模板、退货政策、备货天数、其他平台参数、父 SKU）与 `ecom_publish_variant`（物料、平台 SKU、变体属性、条码、售价、库存、成本、建议价、预估利润与利润率、回写的平台 SKU ID 与在线商品）。新建时一次选多个店铺，每个平台可选刊登模板，价格模板按物料参考成本算出建议价作为初始售价；草稿的主内容修改后可勾选字段应用到草稿 / 失败 / 已下架的店铺记录，也可继续增加店铺。图片取物料图片（含 SPU 下各 SKU 的主图，可排序增删）或填写地址；系统内的相对地址（`/api/files/...`）按 `lemon.ecom.public-url`（`application.yml`，环境变量 `LEMON_ECOM_PUBLIC_URL`，含 `/api` 的后端外网地址，如 `https://erp.example.com/api`）拼成公网地址交给平台。没有配置时：刊登中心顶部、图片编辑处显示警告和配置说明（`GET /ecom/publish/settings` 返回 `publicUrlConfigured`），提交发布时含相对地址的记录不通过并提示配置；也可以直接使用 https 开头的公网图片地址（图床 / CDN） |
| 发布 | 状态 `PublishStatus`：草稿 →（提交）待发布 → 发布中 → 成功 / 失败（显示平台返回的错误，可修改后重试，重试次数累计）→ 已下架。提交时逐条校验（平台是否支持刊登、店铺授权、变体与售价、必选类目、图片数、图片公网地址），通过的变为待发布并由 `EcomPublishExecutor`（`@Async`）后台执行：`EcomPublishWorker` 领取（待发布 → 发布中，防止重复执行）、调用连接器（不在事务中）、在事务中写结果——成功回写平台商品 ID / 链接、按 店铺 + 平台 SKU 生成或更新在线商品（映射物料、多件装 1，附加 ID 如 eBay offerId、Shopify 变体 ID、亚马逊 productType 写入 `platform_extra`）并记录首次售价（改价来源「刊登」）；平台异步处理（沃尔玛 feed）时保持发布中并记下处理编号。定时任务 `ecom.publishQueue`（每 5 分钟）处理遗漏的待发布（提交超过 2 分钟）、查询异步结果、把没有处理编号超过 30 分钟的记为失败。下架经连接器下架并把在线商品改为下架。日志 `ecom_publish_log`（提交、发布、查询结果、下架） |
| 刊登模板 | `ecom_publish_template`：平台、默认类目、属性默认值、品牌、运费模板、退货政策、备货天数、配送方式、默认价格模板、其他平台参数；编辑时选一个该平台的店铺即可经接口选类目、加载属性（店铺只用于查询） |
| 价格模板 | `ecom_price_template`，`PriceCalculator`：落地成本 = (成本 + 头程 + 其他成本) ÷ 汇率（店铺币种当月汇率）；售价 = (落地成本 + 固定费) ÷ (1 − (佣金率 + 其他费率 + 目标利润率) / 100)，按尾数向上取整（如 .99），不低于最低售价；利润 = 售价 × (1 − 佣金率 − 其他费率) − 固定费 − 落地成本。费率合计不能达到 100%。`POST /ecom/price-template/quote` 试算（成本为空时取物料参考成本）；被刊登模板、刊登记录或调价规则使用的不能删除 |
| 批量改价 / 改库存 | `EcomPriceChangeService`：在线商品多选（最多 500），价格按固定值、百分比 / 金额加减或价格模板公式（成本 = 组成物料参考成本 × 数量），库存按固定值或加减；先预览（新值与预估利润率），执行时按店铺分组推送——价格经刊登连接器 `updatePrices`（逐条结果），库存经订单连接器 `pushInventory`（整批结果，成功时同时更新上次回传数量）；不推送或平台不支持时只改本地（「仅本地」）。推送成功 / 仅本地的更新在线商品，失败的不变，全部写改价历史 `ecom_price_change`（批次号、原值、新值、来源、结果、平台错误）。**手工库存**：改库存时默认把这些在线商品锁定为手工库存（`ecom_listing.stock_locked = 1`，页面可取消勾选），自动库存回传 `ecom.inventoryPush` 的候选（`EcomChannelMapper.selectPushCandidates`）跳过锁定的商品；在线商品列表的状态旁显示「手工库存」，可解除（`PUT /ecom/price-change/stock-lock?locked=false`，同时清空上次回传数量，下一次按可售数重新回传）。不锁定时，自发货已映射的商品会在下一次自动回传时按可售数覆盖 |
| 自动调价 | `ecom_reprice_rule` / `ecom_reprice_log`，`EcomRepricerService` + `RepriceEngine`：适用店铺、平台 SKU（为空为店铺全部在售商品，最多 2000 个）；策略跟随最低价、低于最低价 X（金额或 %）、跟随购物车价（已持有不调）、按目标利润率（价格模板）、按库存 / 销量（可售天数 = 平台库存 ÷ 近 30 天日均销量，高于降价天数降价、低于涨价天数涨价）；底价为固定值或「成本 + 最低利润率」（价格模板推算），最高价可选，结果限制在两者之间并取两位小数；执行间隔 15 – 1440 分钟，定时任务 `ecom.repricer` 每 15 分钟执行到期规则，也可预览（只算不存）/ 立即执行。需要竞品价格的策略执行前，平台支持竞品价格的店铺先拉取并保存快照，其他平台使用 72 小时内最近的手工 / 导入快照。价格变化的写日志：「仅建议」为建议（可应用或忽略），否则经 `applyPrices` 推送并写改价历史（来源自动调价）；缺竞品价格 / 成本的记为跳过，原因按默认语言写入 |
| 竞品价格 | `ecom_competitor_price`：在线商品的竞品最低价与运费（不含本店）、购物车价（含运费）、本店是否持有购物车、卖家数、最低价卖家、来源（接口 / 手工 / 导入）、快照时间；列表可只看每个商品最新一条，竞品最低价低于本店售价时标红 |

**刊登连接器** `publish/connector/PublishConnector`（与订单的 `ChannelConnector` 分开，复用店铺授权，调用前先由订单连接器 `ensureToken`）：能力 `PublishCapability`（CATEGORIES、ATTRIBUTES、PUBLISH、OFFLINE、PRICE、COMPETITIVE_PRICE），方法 `categories`、`attributes`、`publish`（`PublishPayload` → `PublishResult` 成功 / 处理中 / 失败）、`checkPublish`、`offline`、`updatePrices`、`competitivePrices`；`PublishSupport` 提供图片下载与 multipart 上传。店铺页面按 `GET /ecom/publish/capabilities` 决定类目 / 属性是接口选择还是手工填写。

| 平台 | 实现 |
| --- | --- |
| 亚马逊 | Product Type Definitions（searchDefinitionsProductTypes 选商品类型；getDefinitionsProductType 下载 JSON Schema 列出必填与可选值，系统字段不列出）；Listings Items putListingsItem（多变体先父体 parentage_level / variation_theme 再子体 child_parent_sku_relationship，ACCEPTED 为受理、INVALID 的 issues 为失败原因；ASIN 由「同步商品」补上）、deleteListingsItem 下架、patchListingsItem 改价（purchasable_offer）；Product Pricing getCompetitiveSummary 批量（每批 20）取购物车价与最低价 |
| 虾皮 | get_category / get_attribute_tree；media_space/upload_image 上传图片（商户级签名）→ add_item（属性值按名称换 value_id）→ init_tier_variation 建规格（`standardise_tier_variation`，新建商品 5 秒后调用，失败时删除刚建的商品；后续增加规格用 add_model）；unlist_item 下架、update_price 改价 |
| TikTok Shop | 202309 categories / attributes（`category_version` 按站点：美国、东南亚、欧盟、英国、日本 v2，其他 v1，创建商品用同一版本）；images/upload（multipart 签名不含请求体）→ products 创建（skus、sales_attributes、product_attributes，仓库必填，没有填写时取默认发货仓）；prices/update 改价（印尼盾、日元、越南盾为整数）、products/deactivate 下架（检查 `data.errors`） |
| eBay | Taxonomy（get_category_suggestions 搜索、get_category_subtree 浏览、get_item_aspects_for_category）；Inventory API inventory_item → inventory_item_group（多变体）→ offer（运费 / 退货 / 付款政策、发货地点）→ publish / publish_by_inventory_item_group；bulk_update_price_quantity 改价、offer withdraw 下架 |
| Shopify | 无平台类目；productSet（一次带选项、变体、图片与库存，重新发布时带商品 ID 更新原商品）发布，新商品再用 publishablePublish 上架到 Online Store、productVariantsBulkUpdate 改价、productUpdate 改为 DRAFT 下架 |
| 沃尔玛 | 仅美国站；MP_ITEM feed 发布（Item Spec 5.0，版本号过期后在其他参数 specVersion 中填写新版本；异步，定时查询 feed 结果）、PUT /v3/price 改价、DELETE /v3/items 下架；类目填商品类型 |
| Lazada | category/tree、category/attributes；image/migrate → product/create（销售属性写在 SKU 的 `saleProp`）；price_quantity/update 改价（整批被拒绝时逐个更新）、product/deactivate 下架 |
| 速卖通 | seller.category.tree.query 类目、product.schema.get 属性；solution.schema.product.instance.post 按同一份 Schema 发布（属性值换成平台值 ID，自定义规格值用 alias，之后平台审核）；batch.product.price.update 改价（带上原有折扣价）、postproduct.redefining.offlineaeproduct 下架 |
| Temu | 本土店铺：bg.local.goods.cats.get / bg.local.goods.template.get（属性键为 refPid）；bg.local.goods.image.upload、bg.local.goods.spec.id.get（自定义规格值）→ bg.local.goods.add；bg.local.goods.priceorder.change.sku.price 改申报价（生成调价单）、bg.local.goods.sale.status.set 下架（全托管不适用） |
| Ozon | description-category/tree（类目 > 商品类型，ID 为「类目 ID:类型 ID」）与 attribute；/v3/product/import 发布（异步，定时查询 /v1/product/import/info；字典型属性按填写的文字换成字典 ID，多规格用相同的型号名称 9048 合并卡片）；import/prices 改价（不改划线价）、product/archive 下架 |
| 美客多 | domain_discovery 搜索 / categories 浏览、categories/{id}/attributes；POST /items（多变体 variations；带 user_product_seller 标签的卖家每个规格一个刊登，用 family_name 归组）+ description 发布，发布前按 SELLER_SKU 查询已有刊登防止重复；PUT /items 改价（须列出全部变体，漏掉的会被平台删除）、status = paused 下架 |
| 美客多跨境店铺（Global Selling，授权信息 site = CBT） | marketplace/domain_discovery 搜索 / sites/CBT/categories 浏览；POST /global/items 一次发布到多个站点（sites_to_sell，取其他参数 `sites`，没有时取店铺 `cbtSites`，都没有为账号已开通的全部站点；自发货为 remote，平台配送为 fulfillment）。价格为美元，按店铺 `cbtPricing` 提交售价或净收益 net_proceeds（二者互斥，各站点同价，Full 只能用售价）。账号带 user_product_seller 标签时每个规格一个商品（family_name，图片先上传），否则为旧模式 variations（各规格必须同价）；平台自 2026-07-31 起逐步关闭旧模式。平台全托管账号只提交 global_net_proceeds。发布前按 SELLER_SKU 查已有商品，已有的只补缺少的站点，部分站点失败算成功并提示。改价按站点商品提交（开启价格自动化的商品平台自 2026-12-24 起拒绝接口改价）；下架暂停全部站点。实现 `MercadoLibreGlobalPublish` |
| 野莓 Wildberries | object/parent/all（父类目，ID 前加 P）→ object/all（子类目，叶子）、object/charcs 属性（另列必填的包装长宽高与毛重，属性值填俄文）；每个货号一张卡片，尺码在卡片内、平台 SKU 写成「货号-尺码」，其他规格各一张卡片合并为一组；cards/upload 建卡（货号已存在时 cards/update 覆盖，保留原有尺码、条码、证书），异步查询卡片与 cards/error/list → media/save 传图 → 设置售价，都完成才算成功（最长 90 分钟）；upload/task 改价（保留折扣率，折扣前价格为整数，查询任务结果，进入价格隔离按失败）；没有下架接口，下架为清零全部 FBS 仓库库存（回收站中的商品有库存仍会销售，且 30 天后删除） |
| 其他 | 暂不支持从系统刊登与改价（提交时提示），竞品价格手工录入 / 导入 |

**演示店铺**（编码以 `DEMO-` 开头，`EcomPublishSupport.isDemoStore`）不调用平台接口：发布直接记为失败（「演示店铺不调用平台接口」）、改价 / 改库存只改本地、不拉取竞品价格、下架只改本地，避免刊登队列与自动调价用演示授权外呼；演示数据也不生成待发布 / 发布中的记录。

均按官方公开文档实现、用本地模拟服务器测试，**尚未用真实账号联调**，各连接器 javadoc 列出需要核对的点（亚马逊各商品类型的必填属性与 variation_theme、虾皮新版属性接口与规格字段、TikTok 审核结果、eBay Business Policies 与 inventory location、沃尔玛 Item Spec 版本等）。

接口：`/ecom/publish`（列表、`counts`、`draft`、`draft/{id}/stores`、`draft/{id}/apply`、`item/{id}`、`item/{id}/recalc`、`item/{id}/logs`、`submit`、`offline`、`material-images/{materialId}`、`capabilities`、`categories`、`attributes`、`settings`），`/ecom/publish-template`、`/ecom/price-template`（含 `quote`）、`/ecom/price-change`（`preview`、`apply`、`stock-lock`）、`/ecom/repricer`（`{id}/preview`、`{id}/run`、`logs`、`logs/apply`、`logs/ignore`）、`/ecom/competitor-price`（`import`、`fetch`）。权限 `ecom:publish:list/add/edit/remove/push`、`ecom:publishTemplate:*`、`ecom:priceTemplate:*`、`ecom:priceChange:list/add`、`ecom:repricer:list/add/edit/remove/execute`、`ecom:competitor:list/add/remove`；内置角色电商运营拥有全部，总经理只读。系统字典 300–309：`ecom_publish_status`、`ecom_publish_action`、`ecom_price_change_type`、`ecom_price_change_source`、`ecom_price_change_status`、`ecom_price_adjust_mode`、`ecom_reprice_strategy`、`ecom_reprice_floor_mode`、`ecom_reprice_log_status`、`ecom_competitor_source`。演示数据 `publish/demo/PublishDemoContributor`（order 110）：价格模板与各平台刊登模板，8 个草稿刊登到 2 – 3 个店铺（成功、失败带平台错误、已下架、草稿，不生成待发布 / 发布中），近 60 天改价 / 改库存历史，5 条调价规则与近 14 天调价日志，在售商品近 14 天竞品价格快照。测试 `EcomPublishTests`（定价公式、多店铺草稿与单店内容、经亚马逊连接器发布到本地桩服务：失败显示平台错误 → 重试成功生成在线商品、下架、刊登队列超时；批量改价推送成功 / 失败 / 仅本地与改库存、竞品价格录入与拉取、四种调价策略与底价限制、建议的应用与忽略、跳过；手工库存锁定与解除、演示店铺不外呼、未配置外网地址的提示），单元测试 `PricingCalcTest`、`PublishConnectorsTest`、`PublishMoreConnectorsTest`（各平台报文、签名参数、异步结果、返回解析与错误）。

### 多平台渠道接入

一个系统管理多个平台、每个平台多个店铺：店铺记录平台、授权信息（AES-256-GCM 加密，只写不读）、环境（沙箱 / 正式）和可选的自定义接口地址；调用平台接口时框架按店铺组装 `ConnectorContext` 交给该平台的连接器。

| 部分 | 说明 |
| --- | --- |
| 连接器 SPI | 除下述方法外可按需声明：`combinedShipment` / `wholeLineShipment` + `confirmShipments`（合并包裹、拆分件数时一次提交全部运单号，如 Temu）、`pushInventoryBatch`（返回失败的 SKU）、`ShipmentResult.retryLater`（平台还在处理，稍后自动再回传，如 Ozon）、`OrderDraft.cancelRequested`（买家申请取消，框架挂起未发货的订单，变回 false 时自动恢复）。`connector/ChannelConnector`：`info()` 声明授权方式 `AuthType`（OAUTH / KEYS）、授权字段 `CredentialField`、正式与沙箱地址、能力 `ConnectorCapability`（ORDERS、SHIP_CONFIRM、INVENTORY_PUSH、LISTINGS、PLATFORM_STOCK）和文档地址；按能力实现 `fetchOrders`、`confirmShipment`、`pushInventory`、`fetchListings`，OAuth 平台再实现 `authorizeUrl`、`exchangeCode`、`ensureToken`（刷新后 `ctx.updateCredentials` 加密写回）。地址一律取 `ctx.baseUrl(info)`：店铺填了自定义地址时用它（测试时指向模拟服务器），否则按环境取默认地址。`ConnectorInfo` 还可声明 `perStoreBaseUrl`（每店域名不同，如 Shopify）、`redirectNote` / `orderWindowNote`（回调地址、订单时间窗口的说明，消息键，店铺页面显示）和 `lookbackHours`（定时同步额外回看的小时数，如 Ozon 只能按创建时间过滤）；取值固定的字段用 `CredentialField.select` 声明可选值，表单显示为下拉框；连接器自己缓存的令牌、过期时间声明为 `CredentialField.cached`（表单不显示，修改店铺时始终保留）。`confirmShipment` 返回 `ShipmentResult`（CONFIRMED / PLATFORM_MANAGED 平台物流托管 / SKIPPED），平台返回运单号时框架写入订单和还没有运单号的包裹（`EcomPackageService.fillPlatformTracking`）。`OrderDraft` 的订单级 `shippingAmount` / `taxAmount` 有值时优先于明细合计。ID 约定：在线商品 `platformItemId` 为最细一级 ID、`parentItemId` 为所属商品，平台特有 ID 放 `ListingDraft.extra`（存 `ecom_listing.platform_extra`，回传库存时随 `InventoryUpdate.extra` 传回，`warehouseId` 键作为 `platformWarehouseId`）；订单明细没有父 ID 字段，仍可能是「父:子」组合编码，回传库存兼容旧的组合编码（`InventoryUpdate.parentAndChild`）。工具：签名 `ConnectorSigns`；HTTP `HttpJson`（非 2xx 抛 `ConnectorHttpException`，带状态码 / 响应头 / 响应体摘要，令牌与密钥已遮盖；429 / 503 按 Retry-After 或指数退避自动重试，最多 3 次、总等待 30 秒，`lemon.ecom.connector.http-retry.*` 可关闭；`requestRaw` 原样发送字符串请求体，供签名包含请求体的平台使用）；取值与时间换算 `ConnectorJson`（`str`、`decimal`、`unixSeconds` / `unixMillis`、`isoTime`、`firstNonBlank`、`join`，时间一律换算为服务器时区） |
| 已实现的平台 | 亚马逊 SP-API（含静态沙箱）、速卖通、虾皮 Shopee（官方沙箱 `partner.test-stable.shopeemobile.com`）、Lazada（按站点选网关，用测试店铺）、TikTok Shop（Partner Center 测试店铺）、Temu（半托管 / 本土卖家，按区域选网关）、eBay（沙箱 `api.sandbox.ebay.com`）、Shopify（Admin GraphQL，开发商店）、沃尔玛（沙箱 `sandbox.walmartapis.com`）、Ozon（FBS / FBO）、美客多（本地店铺与跨境店铺 Global Selling）、野莓 Wildberries（FBS / FBW，见「野莓 Wildberries」）。均按官方公开文档实现，每个连接器有模拟服务器单元测试（`lemon-ecom/src/test/.../connector`，验证签名、授权、分页、报文与错误），**尚未用真实开发者账号联调**，各连接器 javadoc 中列出了需要核对的点。平台物流（Lazada、虾皮 SLS、Ozon、美客多 me2）的运单号由平台生成，不能由 ERP 回传：回传发货返回平台物流托管，能取到时带回平台运单号写入订单与包裹。虾皮 SLS、TikTok 平台物流（`shipping_type = TIKTOK`）在授权信息填写了 `shipMethod`（pickup / dropoff）时由系统安排发货，没有填写且平台上也没有安排时回传报错 `ecom.error.connectorShipmentNotArranged`；Lazada 打包后通知揽收，跨境店铺按承运商匹配中转仓。TikTok 卖家自选物流：美、英、欧、日用 Mark Package As Shipped，东南亚等站点按平台包裹调 Ship Package。一次性刷新令牌（虾皮、Lazada、TikTok、速卖通、美客多）由 `TokenRefresher` 刷新：经 `ConnectorContext.refreshToken` 跨线程、跨实例独占（`EcomTokenLock`，表 `ecom_token_lock`），拿到锁后先读取数据库最新的授权，别的实例已经刷新过的直接使用；批量回传库存中单个商品被拒绝时其余照常回传（`PushErrors`）；放在 200 响应体中的限流码按 HTTP 429 抛出，保留订单续拉位置 |
| 美客多跨境店铺 | 与本地店铺共用平台 `MERCADO_LIBRE`，店铺表单「店铺类型与站点」（授权信息 `site`）选「跨境店铺」（CBT）时 `MercadoLibreConnector` 转到 `MercadoLibreGlobal`，本地店铺不受影响。**一个跨境账号建一个店铺，覆盖全部站点**（店铺站点选「全球站」GLOBAL、币种 USD）：平台的 refresh_token 只能用一次且只有最后一个有效，多个店铺共用一个账号会互相作废；库存在全局商品（CBT…）上由各站点共用，拆店会互相覆盖；同一 SKU 只需映射一次；价格与订单都是美元。代价是佣金率、店铺时区不能按站点设置，分站点利润看利润报表的「国家」维度。订单不带卖家条件按 last_updated 分段查询全部站点，已取消的另查一次，购物车订单取 `orders` 中的订单号；订单合计 = 折后单价 × 数量（美元，对应账单 `transaction_amount_usd`），平台不提供可信的税额、买家运费归属未说明，都不计入。平台仓（Full）按运单或站点用户的物流方式识别。me2 由平台生成运单号，me1 回传。库存回传到全局商品：旧模式 `PUT /global/items`，User Products 模式 `PUT /global/user-products/{id}`（ID 在 `platform_extra.userProductId`，平台在 200 / 206 响应体中返回的部分失败按失败处理）。按净收益定价的店铺，同步在线商品时不用平台售价覆盖 ERP 价格 |
| 授权 | OAuth：店铺上「授权」调 `POST /ecom/store/{id}/authorize-url` 打开平台授权页，平台回调 `GET /api/ecom/oauth/callback/{平台}`（匿名访问，按签名的 state 确定租户与店铺，30 分钟有效），换取令牌后合并保存、记录授权时间与卖家 ID。回调地址默认按请求推算，部署在反向代理后要配置 `lemon.ecom.public-url`（含 `/api` 的后端外网地址），并在平台开发者后台登记。KEYS：直接填写密钥。修改店铺时提交的授权字段与已保存的合并（留空不修改，OAuth 令牌保留） |
| 同步 | 拉取订单（定时 `ecom.orderSync` 每 30 分钟，增量水位为上次同步时间往前重叠 2 小时。**没有拉完**时——达到连接器的分页上限、亚马逊取到一部分后被限流——连接器用 `ConnectorContext.continueOrdersAt` 记下续拉位置，保存在店铺 `order_cursor`，不推进水位，下次从中断处继续，23 小时内有效；手工指定的起始时间晚于增量水位时不推进水位。**每张订单一个事务**，写入失败（如缺少汇率）的保留内容在 `ecom_order_sync_failure`，不影响其他订单，下次同步自动重试并在店铺上提示。**已有的订单**再次取到时，除平台状态外，还没审核出库的按平台更新件数和金额、补充空的收件信息（待付款的订单平台往往不给），不覆盖人工填写的收件信息，变化后重新执行审单规则）、回传发货（发货事务提交后；网络错误、限流、平台故障由 `ecom.shipRetry` 按 5 分钟到 8 小时退避自动重试，最多 5 次，授权失效或平台明确拒绝的提示人工处理）、回传库存（`ecom.inventoryPush` 每 15 分钟，自发货在售已映射的商品，可售 = ⌊默认发货仓空闲库存 ÷ 多件装⌋ − 保留数量，空闲库存扣除未发货包裹的占用和未分配包裹的订单需求、合计共用该仓的全部店铺，只推变化的；一个 SKU 失败不影响其他）、拉取在线商品（`ecom.listingSync` 每天，不覆盖已有映射，SKU 等于物料编码时自动映射）、令牌维护（`ecom.tokenRefresh` 每小时，失败标记需重新授权），日志 `ecom_sync_log` 保留 90 天（`ecom.syncLogClean`） |
| 页面 | 平台店铺：按连接器声明动态生成授权表单（敏感字段密码框、已设置提示、OAuth 字段只读）、环境开关、高级设置（自定义地址）、同步开关；操作授权、同步订单、同步商品、回传库存、测试授权、同步日志。渠道接入（`/ecom/channel`）：按平台列出各店铺授权状态、环境、各能力最近一次结果与 24 小时失败次数，以及全部同步日志 |

新增平台：实现 `ChannelConnector` 并注册为 Bean，在 `EcomPlatform` 与字典 `ecom_platform` 中加入平台（前端 `npm run gen:enums`，`locales/en-US/dict.js` 补英文），授权字段的显示名称写进 `ecom.properties`（`ecom.label.cred.<平台>.*`）；订单、库存、店铺页面不用改。测试 `EcomSyncHubTests`（用测试连接器覆盖授权、回调、同步、库存回传、商品同步、令牌刷新）。

### 利润与财务

参考领星的利润报表 / 费用管理 / 回款对账：费用细化到平台报告的类型并分摊到 SKU，拆出 VAT / 销售税，按订单口径和结算口径出多维利润，平台回款与银行 / 收款平台到账对账并处理汇兑差额。菜单都在「财务管理 - 平台结算」（990）下：费用映射 `/ecom/fee-mapping`（470）、税务 `/ecom/tax`（471）、回款对账 `/ecom/payout`（472），利润分析页面升级为多维利润报表。前端语言包 `locales/<语言>/ecomProfit.js`。

| 功能 | 说明 |
| --- | --- |
| 费用映射 | `ecom_fee_mapping`（`EcomFeeMappingService`）：平台 + 原始类型名 → 系统类型 `SettlementItemType`，`raw_key` 为去掉首尾空格后的小写（唯一：平台 + `raw_key` + 租户），可停用。导入结算报告时没有填写类型的行先按店铺平台、再按通用映射（平台 OTHER）识别，也接受直接填写的类型名（如 `STORAGE`）；识别不了时提示 `ecom.error.fee.rawTypeUnknown`，整批不导入。`init.sql` 内置亚马逊结算报告（Principal、Commission、FBAPerUnitFulfillmentFee、Storage Fee、StorageRenewalBilling、RemovalComplete、FBACustomerReturnPerUnitFee、FBAInboundPlacementServiceFee、Subscription Fee、CouponRedemptionFee、LightningDealFee、REVERSAL_REIMBURSEMENT / WAREHOUSE_LOST、Current Reserve Amount、Tax / MarketplaceFacilitatorTax-* 等）、虾皮、TikTok Shop 收入报告的常见列名和通用名称（平台租户，`builtin = 1`，新租户由 `EcomProfitTenantInitializer` 复制）。权限 `ecom:feeMapping:list/add/edit/remove` |
| 费用分摊 | `ecom_fee_allocation`（`EcomFeeAllocationService`）：不挂订单（没有平台订单号，或订单不在系统中）且类型可分摊（`SettlementItemType.allocatable`：订单收入、退款、广告费、预留、代收代缴税除外）的结算明细，带平台 SKU 的直接归属该 SKU（SKU）；否则按结算单的 `alloc_method`（QTY 按销量 / SALES 按销售额，为空按类型默认：仓储、长期仓储、移除、入库、配送、退货类按销量，其余按销售额）以店铺在结算周期内（下单时间）各平台 SKU 的销量或本位币销售额为权重分摊，原币与本位币（结算汇率）分别分、尾差记到最后一个 SKU；周期内没有销量的留在店铺（STORE，SKU 为空）。导入、确认、重新分摊时先删后插；费用日期 `alloc_date` 为入账日期（没有时为结算周期结束日），两种口径的利润报表都按费用日期扣除 |
| 税率与订单税额 | `ecom_tax_rate`（`EcomTaxService`）：收件国家 + 店铺站点（空为全部站点；唯一：国家 + 站点 + 租户）→ 税种 `TaxType`（VAT / GST 价内税、SALES_TAX 价外税）、税率（%）、是否平台代扣代缴（Marketplace Facilitator）。订单写入时匹配启用的税率（站点相同的优先，`resolve`）记到订单（`tax_type`、`vat_rate`、`tax_facilitator`），修改收件信息时重新匹配；之后修改税率不影响已有订单，可「重算订单税额」（`POST /ecom/tax/apply?beginDate=&endDate=&storeId=`，`ecom:tax:apply`）。税额（订单币种，`EcomOrderTax`，每次重算利润前计算）：价外税取订单税费；价内税有税费时取税费，没有时按 实付 × 税率 ÷ (100 + 税率) 拆出；都按 (实付 − 退款) ÷ 实付 冲减。平台代扣的记 `withheld_tax`（不计收入、不需申报），否则记 `vat_amount`（需卖家申报的销项税）。**订单利润** = 本位币实付 − (代扣税 + VAT + 佣金 + 配送费 + 退货处理费 `return_fee` + 其他费用 + 退款) × 汇率 − 商品成本 − 物流成本；没有匹配到启用税率的订单两项税额都为 0，利润与原口径一致。`init.sql` 的示例税率（DE / FR / IT / ES / GB / PL / JP 卖家申报的 VAT，AU / SG / CA 平台代扣的 GST，US 平台代收代缴的销售税）**全部停用**，按实际的申报义务启用。权限 `ecom:tax:list/add/edit/remove/apply` |
| VAT 汇总 | `GET /ecom/tax/vat-summary?beginDate=&endDate=&storeId=`：有税种的未取消订单按 收件国家 × 下单月份 × 税种 × 是否代扣 汇总应申报销售额（实付 − 退款 − 税额）、销项税、平台代扣（同一行只有一个币种时给出原币，另给本位币）；进项为已发运 / 已签收头程货件的关税和**进口增值税**（`ecom_inbound.import_vat`，本位币，可抵扣、不计入头程成本，货件表单、补录费用可填写；按店铺站点作为国家、发运月份）；应缴 = 销项税 − 进口增值税。页面「税务」的 VAT 汇总标签页可导出 Excel |
| 回款对账 | `ecom_payout`（`EcomPayoutService`）：结算单导入时按净额生成**未到账**记录（应到账原币 / 本位币、应到账日期 = 结算周期结束日）。**登记到账**（`POST /ecom/payout/{id}/receive`）或**导入流水**（`POST /ecom/payout/import`，`PayoutImportRequest`：到账账户、收款平台（业务字典 `ecom_payout_channel`：PingPong、连连、Payoneer、万里汇、空中云汇、银行、其他）、可选店铺、日期窗口（默认 7 天）、金额容差（默认 2%）；行 `PayoutImportRow`：日期、金额、币种、备注、流水号，可选汇率、店铺编码；流水号重复的跳过，任何一行出错整批不导入）。**自动匹配**：流水币种与结算币种相同时比较原币，流水为本位币（收款平台已结汇）时比较本位币应到账；候选为店铺相符、到账日期与应到账日期相差不超过窗口、金额差不超过 应到账 × 容差 的未到账记录，备注 / 流水号中含结算编号的优先，其次金额差最小、日期差最小，一条记录只匹配一条流水；金额相同为**已到账**，否则为**有差异**；没有匹配到的流水单独记为有差异（`settlement_id` 为空），可手工匹配（`POST /{id}/match?pendingId=`）或删除；已到账 / 有差异的可撤销（`POST /{id}/unmatch`，删除未审核的差额凭证，导入的流水重新记为未匹配）。**汇兑处理**：到账本位币 = 到账金额 × 到账汇率（为空取到账日期所在月），金额差 = (到账 − 应到账) × 到账汇率，汇兑差 = 到账本位币 − 结算本位币 − 金额差（= 应到账 × (到账汇率 − 结算汇率)）；到账为本位币时差额全部记为汇兑差。结算单确认时生成了收款单的，生成一张差额凭证（`FinVoucherService.createGenerated`，来源 FX「期末调汇」，来源单号为结算编号，未审核）：到账账户与收款单账户相同时 借 / 贷 该账户 = 差额合计，不同时 借 到账账户（到账本位币）/ 贷 收款账户（结算本位币）；汇兑差、金额差分别贷 / 借 财务费用（`AccountRole.FINANCE_EXPENSE`）。没有收款单时只记录差额。页面「回款对账」分待到账、已到账、差异三个标签页（`GET /ecom/payout/summary` 给出各状态的笔数和金额）。权限 `ecom:payout:list/import/receive/remove` |
| 多维利润报表 | `GET /ecom/report/profit`（`EcomProfitService`，`ProfitBasis` × `ProfitDimension`）。先在数据库中汇总 店铺 × 平台 SKU × 收件国家 × 月份 的单元（`EcomProfitMapper.xml`），再汇总到维度：店铺、平台、站点、SKU、SPU（在线商品的父商品 `parent_item_id`，没有时为 SKU）、物料（订单行的物料，没有时取在线商品映射）、负责人（店铺负责人）、国家、月份；`keyword` 按 SKU / 标题 / 父商品 / 物料过滤。指标：订单数（订单级维度按订单第一行计一次）、销量、销售额（含税 / 不含税 = 含税 − 代扣税 − VAT）、平台佣金、配送费、仓储费分摊、广告花费、退款、退货处理费、其他费用、商品成本、头程成本（平台配送订单的物流成本）、尾程运费（自发货订单的物流成本）、VAT、平台代扣税、毛利（不含税销售额 − 各项费用 − 商品成本 − 头程 − 尾程）、毛利率（毛利 ÷ 不含税销售额）、ROI（毛利 ÷ (商品成本 + 头程)）。**订单口径**：下单时间在期间内、未取消的订单，费用取订单上的值（结算回写前为估算），订单级金额按行金额占订单各行合计的比例分到 SKU；**结算口径**：结算明细的入账日期（没有时为周期结束日）在期间内，挂订单的明细按订单行占比分到 SKU，不挂订单的订单收入 / 退款按店铺计入，代收代缴税从收入中扣除，件数、成本、头程、尾程、VAT 取首次结算（最早一笔订单收入入账）在期间内的订单，金额按结算单汇率折算。两种口径都扣除费用分摊（按费用日期）和广告花费（`ecom_ad_daily` 按广告日期，店铺币种按当月汇率折算，没有汇率时报错）；分摊与广告只到 店铺 × SKU × 月份，按含税销售额占比分到收件国家；结算明细中的广告费不计入（避免与广告日报重复）。页面合计行的毛利率、ROI 按合计重算 |

内置角色：电商运营有费用映射、重新分摊（利润报表已有）；会计、出纳有税务与回款对账的全部操作；总经理、普通用户只读（费用映射、税务、回款对账、利润报表）。

**结算生成的收款单被删除**：财务「收款单」删除时 `FinSettlementService` 在同一事务发布 `FinSettlementDeletedEvent`，`EcomSettlementReceiptListener` → `EcomSettlementService.onReceiptDeleted`：回款对账已登记到账并生成差额凭证的拒绝删除（提示先撤销到账）；删除该结算单生成、未核销且凭证未审核的平台费用红字应收（`BillSource.PLATFORM_FEE`，`FinBillService.deleteGeneratedIfUnused`，已审核 / 已结账的保留），清空 `ecom_settlement.fin_settlement_id`。结算单保持已确认（费用已回写订单），列表和详情出现「生成收款单」（`POST /ecom/settlement/{id}/receipt?accountId=`，权限 `ecom:settlement:confirm`，也用于确认时没有选择收款账户的结算单）：沿用保留下来的平台费用应收（只冲抵未核销部分），没有时重新生成。

测试 `lemon-admin/src/test/java/com/lemon/erp/modules/ecom/EcomProfitFinanceTests`：费用映射识别（内置 / 自定义 / 大小写、无法识别整批不导入、汇总栏）、仓储费等分摊（按销量 / 销售额 / SKU 直接归属、广告费不分摊、重新分摊、利润报表扣除）、VAT 拆分与平台代扣（退款冲减、没有税率不拆、补税率后重算）、VAT 汇总（含头程进口增值税）、回款匹配（容差、流水号去重、未匹配、撤销与手工匹配、本位币到账）与汇兑差额凭证、多维利润两种口径（店铺、国家、SKU、物料、月份、平台、关键字）。

已知限制：结算口径中挂订单的明细即使带 SKU 也按订单行占比分摊；进项按店铺站点归属国家（站点代码与国家代码不同时，如 UK / GB，需按站点查看）；收款平台结汇后到账（本位币）的差额不区分手续费与汇率；差额凭证使用「期末调汇」来源，在凭证管理中按来源单号（结算编号）查找；导入结算单后才写入的订单要在确认（或重新分摊）后才不再参与分摊。

**店铺时区**：订单的 `order_time` 按服务器时区保存，`store_time` 为店铺时区的下单时间（`StoreTimes`，店铺没有设置时区时相同）。利润分析、VAT 汇总、费用分摊、销量统计、商品分析、运营绩效、促销效果按 `store_time` 归日、归月，与平台后台一致；看板（实时）、销量预测与断货判断（与库存快照同一口径）、补货的滚动销量、订单列表按 `order_time`。修改店铺时区后自动重算该店铺已有订单的 `store_time`（按夏令时分段批量更新）。

**平台配送订单自动出库**：店铺开启 `auto_outbound` 后，定时任务 `ecom.autoOutbound`（每 30 分钟）把平台已发货、待处理的平台配送订单从平台仓出库记账，每张一个事务，失败的记为异常并写明原因（如平台仓库存不足），不反复重试。

**结算记账**：平台费用按结算明细类型取「凭证科目设置 → 电商平台费用」的科目，预留 / 释放默认其他应收款（1221）、代收代缴税默认其他应付款（2241），其余默认销售费用；各科目按结算汇率折算，费用为红字应收，预留释放、赔偿等平台付给卖家的合计为正时为蓝字应收，合计 =（订单收入 + 退款）− 净额。净额不是正数的结算单没有收款，确认时照常生成平台费用应收，余额由以后的回款冲抵。

### 数据分析

「运营管理 - 数据分析」（菜单 996）：销量统计 `/ecom/sales-stats`（490）、销量预测 `/ecom/forecast`（491）、商品分析 `/ecom/product-analysis`（492）。代码在 `modules/ecom/analytics`（Mapper 在子包 `analytics.mapper`，由 `AnalyticsMapperConfig` 单独登记扫描；XML 在 `mapper/ecom/analytics/`），前端 `views/ecom/sales-stats`、`forecast`、`product-analysis`，接口 `api/ecom/analytics.js`，语言包 `locales/<语言>/ecomAnalytics.js`。与利润分析一样统计全公司数据（不按数据权限过滤），金额为本位币，比率为百分数；统计都在 `EcomAnalyticsMapper.xml` 中 `GROUP BY`，下单时间按区间条件（不对 `order_time` 套函数），按天聚合用 `CAST(order_time AS DATE)`，只读关联 wms 的库存、批次、流水、成本表。

| 表 | 说明 |
| --- | --- |
| `ecom_stock_snapshot` | 每日库存快照：日期 × 在线商品（唯一）、店铺、配送方式、平台仓可售、本地仓可售、按配送方式的可售数（≤ 0 为断货）。可售 = 店铺平台仓 / 默认发货仓的空闲库存（库存 − 冻结）÷ 多件装，组合商品为各组件 ⌊空闲 ÷ 用量⌋ 的最小值，向下取整。定时任务 `ecom.stockSnapshot`（`EcomStockSnapshotJob`，每天 23:50）记录启用店铺的在售且已映射的 SKU，每批 500 个一个事务，同一天重复执行覆盖，保留 730 天 |
| `ecom_forecast` | 每个 SKU 每天的预测量（只存所选方法）：在线商品、店铺、日期（唯一）、预测量、方法、生成时间 |
| `ecom_forecast_sku` | SKU 的预测汇总：所选方法、手工指定的方法 `fixed_method`、四种方法的回测 MAPE、最近 28 天实际日均、未来 30 / 60 / 90 天合计、回测误差标准差 σ、最近 120 天断货天数 `stockout_days`、最近 28 天断货日补偿后的日均 `adjusted_daily` |
| `ecom_forecast_event` | 促销 / 节假日系数日历：名称、起止日期（含）、店铺（空为全部）、系数（0.01 ~ 20）、说明 |
| `ecom_forecast_setting` | 预测参数（每租户一行，没有时取默认）：α 0.3、β 0.1、移动平均天数 28、星期系数周数 8、排除断货日 `exclude_stockout`（默认 1）、断货阈值 `stockout_threshold`（默认 0） |

**销量统计**（`ecom:salesStats:list`，导出 `ecom:salesStats:export`）：`GET /ecom/analytics/sales/matrix`（`SalesQuery`：维度 `SalesDimension` = SKU（店铺 × 平台 SKU）/ SPU（店铺 × 父商品，没有父商品按 SKU）/ MATERIAL（物料，组合行按 `ecom_order_item_part` 展开、金额按分摊比例，未匹配物料的行不计）/ STORE / PLATFORM / COUNTRY，粒度 `SalesGrain` = DAY / WEEK（周一开始）/ MONTH，日期范围最长 366 天、按日最多 92 天，店铺、平台、关键字）。数据库按维度 + 天汇总，周 / 月在 Java 中归并；返回各时间段的件数与销售额（行实付 = 商品 + 运费 + 税 − 优惠，× 订单汇率，与利润分析一致；不含已取消订单）、行合计、环比（紧挨在前的同样天数）、同比（去年同期）与增长率、各列合计。`GET /ecom/analytics/sales/sku-trend?listingId=`：单个 SKU 每天的件数、销售额叠加当天快照（平台仓、本地仓、可售、是否断货）。前端矩阵表 + 走势图，Excel 由前端按当前指标导出。

**商品分析**（`ecom:productAnalysis:list`，导出 `ecom:productAnalysis:export`，接口 `/ecom/analytics/product/*`）：

| 接口 | 口径 |
| --- | --- |
| `abc` | 按 SKU 的销售额或毛利（`metric`；毛利 = 行实付 × 汇率 − 订单级费用 / 退款 / 物流成本按本行金额占比分摊 − 行成本，同利润分析）从高到低累计：累计占比（不含本行）< A 阈值为 A，< B 阈值为 B，其余 C（默认 70 / 90，须 0 < A < B ≤ 100）；指标 ≤ 0 的为 C、不计入合计；返回各类 SKU 数、指标与占比 |
| `slow` | 动销率 = 最近 `days` 天有销量的在售 SKU ÷ 在售 SKU；滞销 = 在线商品映射的物料（单品取映射物料、组合取组件）中有库存（全部仓库合计）且最近 `days` 天没有销量（含组合组件），金额 = 库存 × `wms_material_cost` 实时移动加权单价（没有时取参考成本）；库龄：批次库存取 `wms_batch` 首次入库时间，没有批次的按入库流水（不含调拨）倒序先进先出推算，最多往前 730 天（更早的按 730 天），返回最长 / 加权平均库龄与 0-30 / 31-90 / 91-180 / 181-365 / 365+ 各段数量 |
| `sell-through` | 物料：期初 = 当前库存 − begin 之后的流水，期末 = 当前库存 − end 之后的流水，期间入库 = 入库单的正数流水（不含销售退货、调拨、盘点），销量为平台订单的物料数量；售罄率 = 销量 ÷ (期初 + 入库)，周转天数 = (期初 + 期末) ÷ 2 ÷ 日均销量，可售天数 = 当前库存 ÷ 日均销量 |
| `stockout` | SKU：期间内快照天数、可售 ≤ 0 的天数与占比、最近断货日（只列有快照的） |
| `new-products` | 首单（全部历史最早的订单）落在期间内的 SKU（默认最近 90 天，最多 500 个），首单日起 30 天的件数、订单数、销售额、断货天数，日均按已过天数（最多 30） |
| `return-rate` | 期间内下单的订单（默认最近 90 天）：退回件数（退货退款单不含已关闭的）÷ 销量、退款（× 退货单汇率）、主要原因与各原因件数，以及全部的原因分布 |

**销量预测**（`ecom:forecast:list`；立即生成 `ecom:forecast:generate`；预测参数与指定方法 `ecom:forecast:edit`；维护事件 `ecom:forecast:event`）：算法在 `ForecastEngine`（纯计算，单元测试 `ForecastEngineTest`）：

- 历史：每个在售 SKU（启用店铺）最近 120 天（到昨天）的日销量，从首次有销量的那天起截取；促销 / 节假日日期的销量先 ÷ 当天系数作为基线（同店铺和全部店铺的事件，重叠相乘），预测结果再 × 目标日系数。
- 断货日（`EcomStockoutService`）：每日库存快照中按配送方式的可售数不大于断货阈值的那天为断货日（没有快照的日期不算）。开启「排除断货日」时，断货日的销量替换为前后 14 天内非断货日的日均（不足 3 天时取整段的正常日日均），只调高不调低（断货当天仍然卖得多的保留实际值）、全部断货时不调整（`StockoutCalc.adjust`，纯计算）；首次销量之前的断货不补偿。预测详情返回 `stockoutDates`（总是标出）与补偿后的 `adjusted`，图中红点标断货日、橙色虚线为补偿后的销量；列表显示断货天数与排除后的日均。
- 方法 `ForecastMethod`（系统字典 `ecom_forecast_method`）：MA 最近 N 天日均；WMA 最近 N 天按 1..N 线性加权；HOLT 线性趋势（L = αy + (1 − α)(L + T)，T = β(L − L′) + (1 − β)T，初始水平取前 7 天日均、趋势 0，第 h 天 L + hT，不为负）；SEASONAL 最近 K 周每个星期几的日均 ÷ 总日均为星期系数（不足 14 天或没有销量时为 1），去掉星期因素后做 WMA 再乘目标日系数。
- 回测与选择：留出最近 28 天，用之前的数据预测这 28 天，按天计算 MAPE（只计实际 > 0 的天）；默认用 MAPE 最小的方法（相同时比 28 天绝对误差合计），回测期没有销量时按绝对误差，历史不足 42 天时用 MA；`fixed_method` 不为空时用指定的方法。80% 区间 = 预测 ± 1.28σ（σ 为所选方法回测日误差的标准差，没有回测时为最近 28 天销量的标准差，下限不为负）。
- 生成：`EcomForecastService.generate(storeId)`，定时任务 `ecom.forecast`（`EcomForecastJob`，每天 04:00，全部 SKU）；每批 200 个 SKU 读取历史、计算，同一事务内按「SKU + 日期 ≥ 今天」删除旧结果后多值 INSERT（每条语句最多 1000 行）并替换汇总，一批失败时逐个重试；全量生成后删除过去日期的预测和本次没有再生成（已停售）的结果。
- 接口：`GET /ecom/analytics/forecast`（列表）、`GET /{listingId}`（详情：最近 120 天历史、四种方法 90 天预测与 MAPE / 绝对误差 / 30 / 60 / 90 天合计、区间、所选方法的回测、相关事件；按当前参数现算）、`PUT /{listingId}/method`（`{method}`，为空恢复自动，随即重新生成该 SKU）、`POST /generate?storeId=`、`GET / PUT /setting`、`GET / POST / PUT / DELETE /event`。

**供补货建议使用**：`EcomForecastService.dailyForecast(Collection<Long> listingIds, int days)` → `Map<在线商品 ID, DailyForecast>`（`method`、`startDate` = 今天、`daily` 为从今天起 `days` 天每天的预测量、`stored`，`total()` / `average()`；`days` 为 1 ~ 90）。优先取定时任务生成的结果，没有结果（新上架、还没生成、已停售）的现算不保存；不存在的在线商品不在结果中；`averageDaily(listingIds, days)` 直接返回预测期日均。补货建议勾选「按销量预测」时（`ReplenishWeights.forecast`）取未来「补货周期 + 安全天数」天的预测平均作为日均，否则用排除断货日后的加权日均；`stockoutWindows(listingIds, today, maxDays)` 给补货建议提供最近一段时间的断货日与断货日销量（按预测参数的阈值，未开启排除时为空）。

**AI 问数**：`ecom_sales_forecast`（`ecom/ai/EcomForecastTool`，权限 `ecom:forecast:list`）：按店铺 / SKU 关键字返回未来 N 天（1 ~ 90，默认 30）的预测合计与日均、方法与 MAPE、近 28 天日均、30 / 60 / 90 天预测，没有生成过的现算；`ecom_product_analysis`（`EcomProductAnalysisTool`，`ecom:productAnalysis:list`）：`view` = ABC（可按类别筛选，含各类汇总）/ SLOW_MOVING（含动销率、滞销金额）/ RETURN_RATE（含原因分布），结果为 `{汇总字段, rows}`。

**电商看板**（`/ecom/dashboard`，`ecom:dashboard:list`，代码在 `ecom/dashboard`：`EcomDashboardService`、`EcomDashboardController`、`EcomDashboardMapper.xml`，前端 `views/ecom/dashboard` 的 `KpiPanel`、`TodoPanel`、`HourlyChart`、`RankPanel`，接口 `api/ecom/dashboard.js`）：与利润分析一样统计全公司，金额为本位币，不含已取消订单。

| 接口 | 口径 |
| --- | --- |
| `GET /ecom/dashboard/kpi?storeId=` | 今日（[今天 0 点, 现在)，环比昨日同一时段、同比去年同日同一时段）、昨日（环比前一天、同比去年同日）、本月（[1 日, 现在)，环比上月同期 [上月 1 日, 现在 − 1 个月)、同比去年同月同期）的订单数、销售额、件数、客单价、订单利润（未扣广告与费用分摊），`mom` / `yoy` 为各指标增长率（%，上期为 0 时为空）。本月扣除广告与费用分摊的利润仍取 `/ecom/report/overview` 的 `monthProfit` |
| `GET /ecom/dashboard/hourly?storeId=` | 今日（到当前小时）与昨日每小时的订单数和销售额（`HOUR(order_time)` 分组），页面可切换按小时 / 累计、销售额 / 订单数 |
| `GET /ecom/dashboard/top-sku?by=QTY\|SALES\|PROFIT&limit=10` | 取 `EcomReportService.bySku`（利润扣除广告花费，与利润分析的 SKU 口径一致）排序 |
| `GET /ecom/dashboard/store-rank`、`platform-share` | 取 `EcomReportService.byStore`：店铺按销售额排序带利润率；平台按销售额汇总，占比为百分数 |
| `GET /ecom/dashboard/todos` | 待处理事项：汇总各功能的 `EcomDashboardTodoProvider`（扩展点：Spring Bean 返回当前用户有权限、数量大于 0 的 `EcomDashboardTodo`：标识、标题、数量、单位、跳转路径与查询参数、色调、图标名、排序；同一标识只保留一个，单个提供者出错只记日志）。已实现：`EcomCoreDashboardTodos`（待审核 / 异常 / 逾期未发货订单、在途货件、紧急补货）、`EcomCsDashboardTodos`（买家消息超时 → `/ecom/cs-message?tab=OVERDUE`，差评待处理 → `/ecom/cs-review?handleStatus=PENDING`）、`EcomChannelDashboardTodos`（店铺授权失效、店铺同步失败 → 渠道接入，广告同步失败 → `/ecom/ad?tab=auth`）、`EcomOwhFbaDashboardTodos`（待推送海外仓的包裹、海外仓推送失败 → 海外仓出库，待提交的 FBA 索赔、即将到期的索赔 → FBA 索赔）。其他功能实现同一接口即可出现在看板上 |

页面：关键指标三张卡片（销售额 + 环比 / 同比，下方订单数、件数、客单价、订单利润及环比，悬停看对比期的值）、本月利润与费用、待处理事项（图标按后端返回的名称映射，点击按 `path` + `query` 跳转）、实时销量与销售趋势、Top 10 SKU（按销量 / 销售额 / 利润切换）、店铺排行（条形图，标出利润率，亏损为红色）、平台占比、国家分布、结算费用构成。排行、国家、费用构成需要利润分析权限（`ecom:report:list`）。

内置角色：电商运营全部；采购员、总经理查看三个页面并可导出；普通用户只读。测试：`lemon-ecom/src/test/.../analytics/service/ForecastEngineTest`（移动平均、Holt、星期季节性、MAPE 与选择、事件系数、截取首次销量）、`ProductCalcTest`（ABC、库龄、售罄与周转、快照套数、时间段与日期范围）；集成测试 `EcomAnalyticsTests`（销量矩阵各维度与环比 / 同比、SKU 走势、ABC 与退货率、滞销库龄与动销率、售罄与周转、快照与断货天数、新品、预测生成 / 指定方法 / 事件 / 参数 / `dailyForecast`、AI 工具与权限）。

### 客服与评价

「订单管理 - 售后客服」（菜单 993）：买家消息 `/ecom/cs-message`、评价管理 `/ecom/cs-review`、回复模板 `/ecom/cs-template`、售后工单 `/ecom/cs-ticket`。代码在 `ecom/cs` 包（`connector`、`service`、`controller`、`dto`、`entity`、`model`），Mapper 在 `ecom/mapper`（`EcomMessageThreadMapper` 等），前端 `views/ecom/cs-*`、`components/ecom/cs`（`TemplatePicker`、`AfterSaleModal`），接口 `api/ecom/cs.js`，语言包 `locales/<语言>/ecomCs.js`，后端消息键 `ecom.*.cs.*`。

| 部分 | 说明 |
| --- | --- |
| 客服连接器 SPI | `cs/connector/MessageConnector`（与订单的 `ChannelConnector` 分开，`MessageConnectorRegistry` 按 `EcomPlatform` 查找）：`capabilities()` 声明 `CsCapability`（MESSAGES 拉取会话、SEND_MESSAGE 发送、REVIEWS 拉取评价、REVIEW_REPLY 回复评价、REVIEW_REQUEST 请求评价），`replyHours()` 平台要求的回复时限（默认 24 小时）；`fetchThreads(ctx, since)` 返回 `ThreadDraft`（会话 ID、买家 ID / 名称、未读数、关联订单号、`MessageDraft` 列表），`sendMessage` / `markRead`（`ThreadRef`），`fetchReviews` / `replyReview`（`ReviewDraft`），`requestReview`（`SolicitationResult`）。**复用店铺的渠道授权**：`EcomCsSupport.prepare(store)` 用 `EcomSyncService.requireContext`（即 `EcomStoreService.context`）组装 `ConnectorContext`，平台有订单连接器时先调它的 `ensureToken` 刷新令牌（加密写回店铺），客服连接器只读取 ctx 中的令牌；地址规则相同（店铺自定义地址 &gt; 沙箱 / 正式） |
| 已实现的平台 | **虾皮** `ShopeeChatConnector`：sellerchat `get_conversation_list`（latest → older 按纳秒游标翻页，早于 since 停止）、`get_message`（offset 翻页，`from_shop_id` 为本店的是卖家消息，订单卡片的 `order_sn` 为关联订单）、`send_message`（to_id 为买家）、`read_conversation`；评价 `product/get_comment`（cursor 翻页）/ `reply_comment`；回复时限 12 小时。**TikTok Shop** `TikTokCsConnector`：Customer Service API 202309 的会话、消息（`content` 为 JSON 字符串，SYSTEM / ROBOT 消息跳过，ORDER_CARD 的 order_id 为关联订单）、发送（type = TEXT）、已读；公开文档中没有商品评价接口，评价只支持导入；回复时限 24 小时。**亚马逊** `AmazonSolicitationConnector`：买家消息不开放读取，只实现 Solicitations API 的「请求评价」（先 `getSolicitationActionsForOrder` 确认有 `productReviewAndSellerFeedback`，再 POST；400 / 403 / 404 记为不符合条件）。三者均按官方公开文档实现、用本地模拟服务器做单元测试（`lemon-ecom/src/test/.../cs/connector`），**尚未用真实账号联调**，javadoc 中列出了待核对的点（sellerchat / customer_service 权限申请、时间戳精度、消息顺序、发送报文格式等）。**野莓** `WildberriesCsConnector`：商品页的买家问题（一个问题一个会话，回答经平台审核后公开）与买家聊天进买家消息，评价（含没有文字、直接归档的）进评价管理，可回复和修改回复 |
| 买家消息 | `ecom_message_thread`（店铺 × 平台会话 ID 唯一：买家、关联订单、主题、最近消息与时间、未读数、状态 `CsThreadStatus` 待回复 / 已回复 / 已关闭、回复截止 `reply_deadline`、负责人（新会话默认店铺负责人）、标签、备注）与 `ecom_message`（方向 `CsDirection`、类型、内容、附件 JSON、发送时间、发送状态 `CsSendStatus`、失败原因、模板、回复人；会话 + 平台消息 ID 唯一）。**同步**（`EcomCsSyncService`，定时任务 `ecom.csMessageSync` 每 10 分钟，或按店铺手工同步 `POST /ecom/cs/thread/sync/{storeId}`）：增量起点为上次成功同步往前 30 分钟（第一次 7 天），平台接口在事务外调用，每个会话一个事务写入（`EcomCsThreadService.saveThread`：消息按平台 ID 去重；会话没有订单号时按买家名称关联店铺中最近的订单；未读数取平台值，没有时累加新的买家消息），同步日志 `ecom_sync_log` 类型 MESSAGES。**状态与超时**：最近一条已发送的卖家消息之后还有买家消息为待回复，回复截止 = 其中最早一条 + 平台回复时限，过了截止为超时（列表 `overdue`，`?overdue=true` 筛选，`/counts` 返回各状态与超时数）；已关闭的会话收到新消息重新变为待回复，截止从新消息算起。**回复**（`POST /{id}/reply`）：先保存为发送中，事务外调用平台接口，成功为已发送（记录平台消息 ID）、失败记录原因并返回，可 `POST /message/{id}/resend` 重发；`recordOnly` 只登记（已在平台后台回复，或平台不支持发送）。打开会话 `POST /{id}/read` 本地未读清零并尽量同步平台已读。订单侧栏 `GET /{id}/order` 按订单的数据权限返回关联订单与买家最近 5 张订单，`PUT /{id}/order` 按平台订单号改关联 |
| 回复模板 | `ecom_reply_template`：名称 + 语言（业务字典 `ecom_cs_language`：英、德、日、西、法、意、中，租户可扩展）唯一，可限定平台、场景、顺序、状态。变量 `{buyerName}` `{orderNo}` `{trackingNo}` `{carrier}` `{productName}` `{storeName}`：`GET /ecom/cs/template/{id}/render?threadId= / reviewId= / orderId=` 按会话 / 评价关联的订单替换（`EcomReplyTemplateService.renderText`），取不到值的变量替换为空并在 `missing` 中列出，不认识的变量原样保留。`init.sql` 预置几条示例模板（平台租户） |
| 评价监控 | `ecom_review`（店铺 × 评价 ID 唯一；平台商品 ID / SKU 匹配在线商品，评分、标题、内容、评价人、日期、关联订单、回复、处理状态 `CsReviewStatus`、处理人与说明、来源 IMPORT / SYNC）与 `ecom_feedback`（店铺反馈，如亚马逊 Feedback Manager）。**导入**（`POST /ecom/cs/review/import`、`/feedback/import`，`ReviewImportRow` / `FeedbackImportRow`，`ImportExecutor` 整批校验）：没有评价 / 反馈 ID 的按内容生成稳定 ID，重复导入更新不重复；**同步**（平台支持 REVIEWS 时，定时任务 `ecom.csReviewSync` 每小时，或手工 `POST /sync/{storeId}`，日志类型 REVIEWS）。**低分提醒**：评分不超过 3 星（`CsConstants.LOW_RATING`）的新评价 / 反馈处理状态为待处理、处理人为店铺负责人，并发站内消息（类别预警，去重键按记录，只提醒一次）给负责人，店铺没有负责人时发给有 `ecom:csReview:edit` 的用户。**统计**：`/summary`（评价数、平均分、差评数与差评率、待处理、已回复）、`/trend`（按天的评价数、平均分、差评数，默认最近 30 天，没有评价的日期补 0）、`/sku-stats`（按 店铺 + SKU 的平均分、差评率），均在 XML 中 GROUP BY。回复：同步来的评价调用平台接口（可只登记），导入的评价和店铺反馈只登记回复内容 |
| 请求评价 | `ecom_review_request`（每张订单一条：结果 `CsRequestStatus` 已发送 / 不符合条件 / 失败、说明、时间）。`GET /ecom/cs/review/request` 列出发货后 5–30 天（平台配送订单没有发货时间时按下单时间）的订单与请求结果，`POST /ecom/cs/review/request` 逐张请求（已成功的不再调用平台，不符合条件、失败的可再次请求），每店每批一条同步日志（类型 REVIEW_REQUEST）；定时任务 `ecom.csReviewRequest`（每天 10:30，**默认停用**）自动请求窗口内还没请求过的订单（每店每次最多 100 张） |
| 售后工单 | `ecom_cs_ticket`：会话 / 评价 / 店铺反馈「转售后」（`POST /ecom/cs/ticket`，`EcomCsTicketService.create`，一个事务）。退货退款、仅退款调用 `EcomReturnService.create`（与退货退款页面相同的校验，记录单号）；补发调用新增的 `EcomOrderService.createManual`：按原订单的收件信息和所选行件数新建一张手工订单（平台订单号 = 原单号 `-RS1`、`-RS2`…，金额 0，自发货，备注「补发：原订单 xxx」），与导入的订单一样匹配在线商品、执行审单规则，之后正常审核、打单、发货，出库成本记在这张订单上（利润为负即补发成本）。来源是待处理的评价 / 反馈时改为处理中。列表显示生成的退货单 / 补发订单及其当前状态 |

**权限**：`ecom:csMessage:list/reply/edit/sync`、`ecom:csReview:list/import/reply/edit/sync/request/remove`、`ecom:csTemplate:list/add/edit/remove`、`ecom:csTicket:list/add`（模板下拉 / 替换允许有回复消息或回复评价权限的人使用）。内置角色：电商运营全部，总经理、普通用户只读。字典：系统字典 `ecom_cs_thread_status`、`ecom_cs_review_status`、`ecom_cs_ticket_type`、`ecom_cs_send_status`，业务字典 `ecom_cs_language`；`ecom_sync_type` 增加 MESSAGES、REVIEWS、REVIEW_REQUEST。

**AI 草拟与翻译**：ecom 只依赖 `framework/ai/AiTextGenerator`（见「智能（AI）→ 业务模块调用模型生成文本」），封装在 `ecom/ai/text/EcomAiTextService`，接口 `/ecom/ai/*`（`EcomAiTextController`，前端 `api/ecom/aiText.js`、`components/ecom/ai/AiTextButton.vue` 与 `useEcomAi`）：

| 接口 | 说明 |
| --- | --- |
| `GET /ecom/ai/status` | 登录即可：`{available, reason}`，「AI 设置」中没有开启「AI 写作」（或没有 ai 模块）时为不可用，页面按钮禁用并提示原因，有 `ai:config:list` 的用户显示「去开启」 |
| `POST /ecom/ai/cs/thread/{id}/draft` | 草拟会话回复（`ecom:csMessage:ai`）：带店铺与平台、买家、关联订单（订单号、状态、下单 / 发货时间、承运商、运单号、预计送达、收件国家、商品明细，按订单数据权限读取，不带买家电话和地址）、最近 20 条消息；默认使用买家最近一条消息的语言，可指定语言（业务字典 `ecom_cs_language`）和补充要求（如「同意补发」）；提示词要求只用提供的数据、不承诺数据外的退款补发、遵守平台规则（不留站外联系方式、不索要好评），结果放入回复框人工确认后再发送 |
| `POST /ecom/ai/cs/translate` | 翻译（`ecom:csMessage:ai`）：`target` 为语言代码时译成该语言（买家消息旁的「翻译」译成界面语言）；`target` 为空、带 `threadId` 时把回复框中的文字译成买家的语言（参考买家最新消息判断语言） |
| `POST /ecom/ai/cs/review/{id}/draft`、`/cs/review/translate` | 评价回复草拟与评价翻译（`ecom:csReview:ai`）：差评致歉并引导通过平台消息联系、好评致谢，默认用评价的语言 |
| `POST /ecom/ai/listing/translate`、`/listing/optimize` | 供刊登使用（`ecom:listing:add` 或 `edit`）：`EcomAiTextService.translate(text, 语言)`、`optimizeListing(平台, 标题, 描述, 语言, 标题最大长度, 补充要求)` 返回 `{title, description}`（模型按 JSON 输出，允许包在代码块中，不是 JSON 时整段作为描述） |

按钮权限 `ecom:csMessage:ai`（5600，买家消息下）、`ecom:csReview:ai`（5601，评价管理下），内置角色超级管理员、电商运营。用量记在「AI 写作」（`AiFeature.WRITE`）下，受月度上限控制。

**已知限制**：亚马逊买家消息不能同步（平台不开放）；TikTok 评价只能导入；补发订单回传发货时平台没有这张订单号，回传失败只记日志；新租户不复制示例回复模板。测试 `EcomCsTests`（测试客服连接器：会话同步去重与未读、超时计算、回复与失败重发、只登记、模板变量、评价导入与低分提醒、统计、评价同步与回复、请求评价、转售后生成退货退款单 / 补发订单），连接器单元测试 `ShopeeChatConnectorTest`、`TikTokCsConnectorTest`、`AmazonSolicitationConnectorTest`。

### 广告管理

页面「结算与分析 → 广告数据」（`/ecom/ad`，多个页签：概览、活动、搜索词、SKU 与 TACOS、规则、分时策略、执行日志、日报明细、广告授权）和「广告规则」（`/ecom/ad-rule`，规则与执行日志，菜单 480）。参考领星「广告管理 / 广告规则 / 分时调价」：从导入看数据升级为能维护结构、能自动优化。

| 部分 | 说明 |
| --- | --- |
| 广告结构 | `ecom_ad_campaign`（店铺、广告类型 `EcomAdType` SP / SB / SD / GENERIC（字典 `ecom_ad_type`）、名称、平台活动 ID、状态 `EcomAdStatus`（启用 / 暂停 / 已归档，字典 `ecom_ad_status`）、日预算、竞价策略、投放方式、开始 / 结束日期、标签）→ `ecom_ad_group`（默认竞价）→ `ecom_ad_target`（类型 `EcomAdTargetType` 关键词 / 商品投放 / 自动投放 / 否定关键词，文字或表达式，匹配方式 `EcomAdMatchType`（字典 `ecom_ad_match_type`），平台投放 ID，状态，竞价 `bid` 与基准竞价 `base_bid`、当前分时系数 `schedule_factor`）。来源：广告接口同步（按平台 ID 对应，本地有平台 ID 但平台不再返回的标记为已归档）、报告导入（按名称自动建立）、手工维护（`EcomAdStructureService`）。名称、标签等本地字段直接修改；**竞价 / 预算 / 状态**经 `EcomAdChangeService`：店铺有广告接口且对象有平台 ID 时先调接口（不在事务中），成功后再写本地并记执行日志（来源 MANUAL）；没有接口时只改本地（视为已在平台后台修改） |
| 日报与统计 | 广告日报 `ecom_ad_daily` 追加 `campaign_id`、`ad_group_id`、`ad_level`（`EcomAdDailyLevel`：PRODUCT 活动 × SKU（默认，旧版导入也是）/ CAMPAIGN 只有活动级数据），已有列的含义与旧版导入（`POST /ecom/ad/import`、`/ecom/ad/summary`）不变，导入时按活动名称关联（或建立）活动。**利润分析仍按 `ecom_ad_daily` 汇总花费，同一店铺、日期、活动的花费只记一次**：推广商品报告写日报（同一 SKU 在多个广告组时合并为一行、广告组为空），活动报告只在该活动当天还没有推广商品数据时写一行活动级日报，之后导入推广商品数据时删除它。活动报告另写 `ecom_ad_stat`（CAMPAIGN 级），投放报告写 `ecom_ad_stat`（TARGET 级），搜索词报告写 `ecom_ad_search_term`（按 店铺 + 活动 + 日期范围 整体替换）；这三者只用于层级报表和规则，不进利润。所有数据重复导入都是覆盖 |
| 报告导入 | `POST /ecom/ads/report/import`（`ecom:ad:import`，`AdReportImportRequest`：店铺、报告类型（为空按表头识别）、新建活动的广告类型、表头与各行文字）。前端读取亚马逊广告后台下载的 xlsx / csv（`views/ecom/ad/reportFile.js`），后端 `EcomAdReportParser` 按英文表头识别：去掉空格标点、转小写、去掉「7 Day / 14 Day」前缀后对应字段（Date / Start Date、Campaign Name / ID、Status、Budget、Ad Group Name、Targeting / Keyword、Match Type、Customer Search Term、Advertised SKU / ASIN、Impressions、Clicks、Spend / Cost、Total Sales、Total Orders、Total Units、Currency），金额去掉货币符号与千分位，日期支持常见格式；有 Customer Search Term 为搜索词报告、有 Advertised SKU / ASIN 为推广商品报告、有 Targeting 为投放报告，否则为活动报告；有错误的行时整批不导入 |
| 广告接口（SPI） | `ecom/ads` 包，与渠道接口分开但沿用同样思路：`AdsConnector`（`info()` 返回 `AdsConnectorInfo`：平台、授权方式、授权字段 `CredentialField`、正式 / 沙箱地址、能力 `AdsCapability`（PROFILES、STRUCTURE、REPORTS、UPDATE_BID、UPDATE_BUDGET、UPDATE_STATE、NEGATIVE_KEYWORDS）、最低竞价、可拉取的报告类型、一次报告最多天数、是否需要配置文件；方法 `ensureToken`、`test`、`profiles`、`fetchStructure`、`fetchReports`（异步报告由连接器内部完成 创建 → 轮询 → 下载）、`applyChanges`（按 localId 返回各项结果，部分失败不影响其他）、`createNegativeKeywords`，以及 OAuth 的 `authorizeUrl` / `exchangeCode`、按广告类型和层级判断能力的 `supports(adType, level, capability)`）。`AdsChange` 带所属活动的广告类型和上级平台 ID（`EcomAdTypeResolver` 在 `EcomAdChangeService.push` 中批量补齐），`AdsReportRow` 带广告类型（新建活动按它），`AdsStructure.adTypes` 为这次完整拉取了的广告类型（只在这些类型中标记归档），`AdsRegistry` 按 `EcomPlatform` 查找，`AdsContext` 带店铺、解密的广告授权、环境、自定义地址、profileId 和令牌写回回调，`AdsHttp` 下载二进制报告（gzip 自动解压）。店铺追加 `ads_credentials`（`CredentialCipher` 加密，只写不读）、`ads_sandbox`、`ads_base_url`、`ads_profile_id`、`ads_sync`、`ads_last_sync_time` / `_message`，只在「广告授权」页签维护（`EcomAdsAuthService` 直接更新这些列，不经过店铺接口） |
| 亚马逊广告 API | `AmazonAdsConnector`（商品推广 SP）+ `AmazonAdsSbSd`（品牌推广 SB、展示型推广 SD）：**授权**为 Login with Amazon OAuth（`AuthType.OAUTH`）——先在「广告授权」中填写广告应用（LWA 安全配置文件）的区域、Client ID、Client Secret，点「使用 Amazon 账号授权」（`POST /ecom/ads/oauth/{storeId}/authorize-url`，先保存表单再取地址）在新窗口打开 LWA 授权页（NA `www.amazon.com/ap/oa`、EU `eu.account.amazon.com/ap/oa`、FE `apac.account.amazon.com/ap/oa`，scope `advertising::campaign_management`，沿用渠道授权的签名 state），同意后回调 `GET /api/ecom/oauth/callback/amazon-ads`（`EcomAdsOAuthController`，不需要登录，比渠道的 `/callback/{platform}` 更具体），`EcomAdsOAuthService` 用授权码换刷新令牌（同时缓存访问令牌）合并写入 `ads_credentials`，再获取配置文件：只有一个时自动选中，多个时页面轮询授权状态（`GET /ecom/ads/oauth/{storeId}/status`）后自动列出供选择（`PUT /ecom/ads/oauth/{storeId}/profile`）；回调地址要登记在安全配置文件的 Allowed Return URLs（反向代理后配置 `lemon.ecom.public-url`），手工填写刷新令牌仍然可用。LWA 刷新令牌换访问令牌（NA / EU / FE 各自的 LWA 地址，缓存并提前 60 秒刷新），请求头 `Authorization`、`Amazon-Advertising-API-ClientId`、`Amazon-Advertising-API-Scope`（profileId，`GET /v2/profiles` 选择）；结构用 SP v3 列表接口（`/sp/campaigns|adGroups|keywords|targets|negativeKeywords/list`，nextToken 分页，vnd 内容类型）；报告用 v3 异步报告（`POST /reporting/reports`：spCampaigns / spAdvertisedProduct / spTargeting / spSearchTerm，DAILY，GZIP_JSON → 轮询 `GET /reporting/reports/{id}`（指数退避，默认最长 30 分钟）→ 下载 url，不带授权头；重复请求 425 时沿用已有报告 ID），销售额 / 订单取 7 天归因；修改用 `PUT /sp/keywords`、`/sp/targets`、`/sp/adGroups`、`/sp/campaigns`（207 多状态按 index 对应），否定关键词 `POST /sp/negativeKeywords`。沙箱 `https://advertising-api-test.amazon.com`。**按公开文档实现、用模拟服务器测试（`AmazonAdsConnectorTest`、`AmazonAdsSbSdTest`），尚未用真实广告账号联调**，需要核对的点写在类注释中。**SB / SD**：结构用 SB v4 `/sb/v4/campaigns/list`、`/sb/v4/adGroups/list`（vnd.sbcampaignresource / sbadgroupresource v4），SB 关键词 `GET /sb/keywords`、商品投放 `POST /sb/targets/list`、否定关键词 `GET /sb/negativeKeywords`，SD `GET /sd/campaigns|adGroups|targets`（startIndex + count，状态小写；受众投放 views / purchases / audience 记为自动投放，表达式按嵌套结构拼成文字）；报告同一套 v3 异步报告：SB 为 sbCampaigns / sbTargeting / sbSearchTerm（没有推广商品报告，活动报告写活动级日报，利润分析按它扣除花费），SD 为 sdCampaigns / sdAdvertisedProduct（promotedSku）/ sdTargeting（没有搜索词报告），销售额 / 订单 / 件数取 sales / purchases / unitsSold；拉取前先探测一页活动，账号没有开通（401 / 403 / 404）或没有活动的类型跳过、也不把本地已有的该类型活动标记为归档。修改：SB 活动 `PUT /sb/v4/campaigns`（预算、状态）、广告组 `PUT /sb/v4/adGroups`（只有状态）、关键词 `PUT /sb/keywords`、投放 `PUT /sb/targets`（都带 adGroupId、campaignId）、否定关键词 `POST /sb/negativeKeywords`；SD `PUT /sd/campaigns|adGroups|targets`（数组报文逐项 code）。**接口不支持的操作明确提示**：SB 广告组没有默认竞价（修改竞价报「请在关键词 / 商品投放上调整」，规则执行记为失败并写原因），SD 没有关键词与否定关键词（添加否定关键词直接报错）；活动详情页对 SB / SD 显示说明并隐藏不支持的操作。分时调价与规则对 SB / SD 的投放竞价、活动预算、状态照常执行 |
| 同步 | 「广告授权」页签：授权（按连接器声明的字段生成表单，敏感字段留空不修改）、获取配置文件、测试、同步（后台执行最近 7 天，结果记在店铺上）、只同步结构。定时任务 `ecom.adsSync`（每天 4:30，参数 `days`，默认 3 天）对开启自动同步的店铺拉取结构与报告，按连接器的最长天数分段请求，单个店铺失败不影响其他 |
| 广告规则 | `ecom_ad_rule`（`EcomAdRuleService`）：对象层级 `EcomAdLevel`（活动 / 广告组 / 投放），范围（店铺、活动名称包含、活动标签任一、广告类型），统计窗口近 N 天（截至昨天），条件（`EcomAdMetric` 花费 / 销售额 / 点击 / 曝光 / 订单 / ACOS / ROAS / CTR / CPC / CVR × `EcomAdOperator`，全部满足，存 JSON），动作 `EcomAdAction`（竞价 ±% 或固定值、日预算 ±% 或固定值，都可设上下限；暂停 / 启用；仅提醒，字典 `ecom_ad_rule_action`；预算只用于活动、竞价不用于活动），执行方式 `EcomAdRunMode`（手动 / 每天某整点），自动执行开关，负责人。指标：活动 = 活动报告（某天没有时取广告日报），广告组 = 投放报告合计（没有时取广告日报），投放 = 投放报告；比率按窗口合计计算，分母为 0 时条件不满足，有花费没有销售额时 ACOS 视为无穷大。竞价按**基准竞价**调整，有分时系数时平台竞价 = 新基准 × 当前系数；同一规则同一对象当天已有日志或有待处理建议时跳过。**预览**（`GET /ecom/ad-rule/{id}/preview`）只计算不保存；**执行**（`POST /{id}/run`，定时任务 `ecom.adRules` 每小时第 10 分钟执行到点的每日规则）写执行日志 `ecom_ad_rule_log`（状态 `EcomAdLogStatus`：待处理 / 已执行 / 已手工执行 / 失败 / 仅提醒 / 已忽略，字典 `ecom_ad_log_status`；含命中时的指标快照）：自动执行时按店铺分批调用 `applyChanges`（事务外），成功的更新本地，没有接口或平台 ID 的保留为待处理；执行后给负责人发站内消息（规则负责人 → 店铺负责人 → 有 `ecom:adRule:list` 的用户）。执行日志中待处理的建议可「执行」（经接口）、「标记已手工执行」（只更新本地）、「忽略」 |
| 分时调价 | `ecom_ad_schedule`（`EcomAdScheduleService`，活动级）：星期（周一起）× 小时的系数表（0.1～3，存 JSON）、最低 / 最高竞价、启用。定时任务 `ecom.adSchedule`（每小时整点）按店铺时区的当前时段，把活动下启用投放（不含否定关键词）的竞价设为 **基准竞价 × 系数**（再限制在上下限和平台最低竞价之间），每次都从基准竞价计算，不会累乘；与当前竞价相同的不提交；经广告接口修改，成功的写本地并记录当前系数；店铺没有广告接口时不执行。保存（启用）时立即应用一次，停用或删除时恢复基准竞价 |
| 分析 | `EcomAdAnalysisService`：层级报表 `GET /ecom/ads/hierarchy?level=CAMPAIGN|AD_GROUP|TARGET`（花费、销售额、订单、ACOS、ROAS、CTR、CPC、CVR，附环比（上一个同样长度的期间）与同比（去年同期），店铺币种）；概览 `overview`、趋势 `trend`（本位币，按统计截止日所在月的汇率，与利润分析的广告花费口径一致；TACOS = 广告花费 ÷ 利润分析的订单销售额）；搜索词 `search-terms`（按 活动 × 广告组 × 投放 × 搜索词 汇总，零转化 = 没有订单且点击不少于 N（默认 10）或花费不少于设定值，标出已否定的词），`POST /ecom/ads/search-terms/negate` 添加为否定关键词（有接口时同步到平台）；SKU 维度 `tacos`（只读调用 `EcomReportService.bySku` 取销售额、利润与广告花费，ACOS 按广告日报的广告销售额） |

接口：`/ecom/ads`（`campaigns`、`groups`、`targets`、`{level}/{id}/bid`、`campaigns/{id}/budget`、`{level}/{id}/status`、`report/import`、`overview`、`trend`、`hierarchy`、`search-terms`、`tacos`、`auth/*`、`sync/{storeId}`、`schedules/*`），`/ecom/ad-rule`（规则、`{id}/preview`、`{id}/run`、`logs`、`logs/apply|manual|ignore`）。权限：`ecom:ad:list/import/remove`（原有）、`ecom:ad:edit`（结构维护、竞价 / 预算 / 状态、否定关键词）、`ecom:ad:auth`、`ecom:ad:sync`、`ecom:ad:schedule`、`ecom:adRule:list/add/edit/remove/execute`；电商运营拥有全部，总经理、普通用户可查看。前端 `views/ecom/ad`、`views/ecom/ad-rule`、`api/ecom/ads.js`、`api/ecom/adRule.js`，语言包 `locales/<语言>/ecomAds.js`。测试 `EcomAdsTests`（测试广告连接器，平台 OTHER，独立 H2 库：报告导入映射到层级且利润口径不重复、层级报表与搜索词否定、规则条件与建议、自动执行与失败、没有接口时的建议与手工标记、竞价上下限、分时系数不累乘、TACOS、接口同步与归档）、`AmazonAdsConnectorTest`、`EcomAdReportParserTest`。

新增平台的广告接口：实现 `AdsConnector` 并注册为 Bean（平台已在 `EcomPlatform` 中），授权字段名称写进 `ecom.properties`（`ecom.label.ads.cred.*`），授权、同步、规则、分时调价页面不用改。**TikTok Ads**（TikTok for Business Marketing API）：OAuth 授权得到 advertiser_id + access token（长期有效），结构为 campaign / adgroup / ad，竞价与预算在 adgroup 上（`/campaign/get/`、`/adgroup/get/`、`/adgroup/update/`、`/adgroup/status/update/`），报告用同步的 `/report/integrated/get/`（按 stat_time_day 维度），没有关键词投放，可声明 STRUCTURE、REPORTS、UPDATE_BID、UPDATE_BUDGET、UPDATE_STATE，把 adgroup 映射为广告组、ad 不建投放（或映射为 PRODUCT 类型的投放）。**Shopee Ads**（Shopee Open Platform v2 的 ads 接口，与店铺接口同一套 partner_id / shop_id 签名，可复用虾皮店铺的授权方式）：按商品的关键词广告与自动广告，接口有 `get_all_cpc_ads_daily_performance`、`get_product_level_campaign_id_list`、`get_product_campaign_setting_info`、`edit_manual_product_ads` / `edit_auto_product_ads`（预算、状态、关键词竞价），报告为按天同步查询，可映射为 活动 = 商品广告活动、投放 = 关键词，`maxReportDays` 按接口限制设置。

### 第四轮：遗留补齐、AI 与看板

本轮补齐前几轮留下的缺口（各功能的细节写在对应章节）：

| 部分 | 内容 | 位置 |
| --- | --- | --- |
| 销量预测排除断货日 | 库存快照识别断货日，预测按前后正常日补偿并在详情中标出，补货建议的加权日均不计断货天数；预测参数增加「排除断货日」与断货阈值 | 「数据分析 → 销量预测」、「跨境电商 → 补货建议」 |
| 亚马逊广告 OAuth | Login with Amazon 授权（签名 state、公开回调换刷新令牌、自动获取配置文件），保留手工填写刷新令牌 | 「广告管理 → 亚马逊广告 API」 |
| 品牌推广 / 展示型推广 | SB / SD 的结构同步、v3 报告、修改接口；接口不支持的操作明确提示；规则、分时调价照常适用 | 「广告管理」 |
| AI 文本生成契约 | `framework/ai/AiTextGenerator`（ai 模块经 `AiModelService` 实现，功能开关「AI 写作」）；电商客服草拟回复 / 翻译、评价回复草拟，`EcomAiTextService` 预留刊登的翻译与优化 | 「智能（AI）→ 业务模块调用模型生成文本」、「客服与评价」 |
| 电商看板 | 今日 / 昨日 / 本月指标与环比、同比，实时销量，Top SKU、店铺排行、平台占比，待处理事项扩展点 `EcomDashboardTodoProvider` | 「数据分析 → 电商看板」 |

菜单：按钮 5600（买家消息「AI 草拟 / 翻译」`ecom:csMessage:ai`）、5601（评价管理「AI 草拟回复 / 翻译」`ecom:csReview:ai`），授予超级管理员、电商运营；没有新增页面和字典。表结构：`ecom_forecast_setting` 增加 `exclude_stockout`、`stockout_threshold`，`ecom_forecast_sku` 增加 `stockout_days`、`adjusted_daily`，`ai_config` 增加 `write_enabled`（都在 `init.sql` 末尾「第四轮：遗留补齐、AI 与看板」段中）。前端语言包 `locales/<语言>/ecomFix.js`，后端消息键 `ecom.*.fix.*`、`ai.enum.feature.WRITE`、`ai.prompt.writeLanguage`。

演示数据（`ecom/demo/fix`）：`SbSdAdsDemoContributor`（order 170）给亚马逊美 / 德 / 日站各生成两个 SB 活动（品牌词、品类词与竞品 ASIN，其中一个已暂停）和两个 SD 活动（浏览 / 购买再营销受众、竞品详情页投放）最近 60 天的活动、投放、SB 搜索词、SD 推广商品报告（经 `EcomAdIngestService` 写入，与接口同步相同的逻辑）；规模按店铺同期订单销售额校准，SB + SD 广告销售额约占店铺销售额的 9%（加上基础数据中约 31% 的 SP，合计约 36%–41%），ACOS 由各投放的 CPC 与转化率决定（SB 约 27%–42%、SD 约 20%–32%）；`StockoutDemoContributor`（order 171）把美 / 德站销量最高的 3 个 SKU 在 10–60 天前销量最低的连续 5 天的库存快照记为断货并重新生成它们的预测，预测详情、补货建议可以直接看到断货日的处理。

测试：集成测试 `EcomRound4FixTests`（断货日在预测与补货中的排除和关闭、Ads OAuth 回调换令牌与单个 / 多个配置文件、SB / SD 结构与报告同步及修改接口限制、SB / SD 未开通时不归档、AI 文本契约未配置 / 已配置（本地模拟模型）/ 关闭、看板环比 / 同比 / 实时销量 / 排行、待办提供者与扩展点），单元测试 `StockoutCalcTest`、`AmazonAdsSbSdTest`、`EcomAiTextServiceTest`。

### FBA 运营

代码在 `modules/ecom/fba`（子包 `connector`、`service`、`controller`、`entity`、`mapper`、`dto`、`model`、`demo`，Mapper 由 `FbaMapperConfig` 单独扫描，XML 在 `mapper/ecom/fba/`），前端 `views/ecom/fba-health`、`fba-removal`、`fba-claim`、`fba-fee-audit`、`amz-report`，接口 `api/ecom/fba.js`，语言包 `locales/<语言>/ecomFba.js`。菜单在「电商 → 库存与物流」下：FBA 库存健康（510）、移除订单（511）、FBA 索赔（512）、FBA 费用核查（513）、亚马逊报告（514）。只用于亚马逊店铺（其他平台提示 `ecom.error.fba.notAmazonStore`）。

| 功能 | 说明 |
| --- | --- |
| 亚马逊报告框架 | `fba/connector/AmazonReportsClient`（复用店铺的 SP-API 授权，调用前 `AmazonSpConnector.ensureToken`）：Reports API 2021-06-30 的 createReport → getReport → getReportDocument → 下载预签名地址（GZIP 解压，按 Content-Type 字符集解码，没有时 UTF-8 严格解码、失败按 ISO-8859-1）；`TsvReport` 解析制表符报告（表头规范化为小写连字符，兼容新旧列名，日期支持 ISO 与 M/d/yyyy、d.M.yyyy）。任务表 `ecom_amz_report`（`AmzReportService`）：创建时先登记再调接口（不在事务中），状态 `AmzReportStatus`：已提交 → 生成中 → 已完成 / 失败 / 已取消；定时任务 `ecom.amzReportPoll`（`AmzReportPollJob`，每 2 分钟）轮询到期任务，生成中的按次数拉长间隔（最长 30 分钟，最多 120 次）；完成后按报告类型交给 `AmzReportHandler` 写入（库存健康、库存流水 / 赔偿、移除订单、预估费用分别由各服务实现）。没有接口授权时在卖家平台下载报告文件后「上传」（`POST /ecom/amz-report/upload`），走同样的处理器。`ecom.fbaDailySync`（`FbaDailySyncJob`，默认启用，参数 `days=30`，只处理启用、有渠道授权的非演示亚马逊店铺，没有时不调用接口）每天给有授权的亚马逊店铺创建库存规划、FBA 库存、分类账、赔偿、移除订单报告。报告类型 `AmzReportType`（字典 `ecom_amz_report_type`）：`GET_FBA_INVENTORY_PLANNING_DATA`、`GET_FBA_MYI_UNSUPPRESSED_INVENTORY_DATA`、`GET_LEDGER_DETAIL_VIEW_DATA`、`GET_FBA_REIMBURSEMENTS_DATA`、`GET_FBA_FULFILLMENT_REMOVAL_ORDER_DETAIL_DATA`、`GET_FBA_ESTIMATED_FBA_FEES_TXT_DATA`，以及结算报告、销售与流量报告（见「亚马逊结算报告」「流量转化」）；处理器默认按制表符解析，其他格式覆盖 `AmzReportHandler.process`。按天的报告（`AmzReportType.daily`）由 `createDaily` 每天登记一个任务，轮询任务每次每店最多提交 2 个；自动生成的报告（`listedOnly`）不能创建，由 `pullListed` 列出后下载 |
| 库存健康 | `ecom_fba_inventory`（店铺 × SKU 只保留最近一次）：库存规划报告写入库龄 0–90 / 91–180 / 181–270 / 271–365 / 365 天以上（兼容 0–30 / 31–60 / 61–90、366–455 / 456 以上的细分列）、30 天发货、预估仓储费；FBA 库存报告写入可售、在途（处理中 + 已发货 + 接收中）、预留、不可售、调查中。没有报告时「按头程推算」（`POST /ecom/fba/health/rebuild`）：在库数量取平台库存快照（没有时取系统平台仓库存 ÷ 多件装），按已签收头程货件先进先出推算库龄（签收记录不够的部分按最早一笔，`FbaHealthCalc.fifoBuckets`），7 天内由报告写入的不覆盖。查询时计算（`FbaHealthCalc`）：日均 = 最近 30 天订单件数 ÷ 30（没有订单取报告的 30 天发货）；可售天数 = 可售 ÷ 日均；冗余 = 可售 − 日均 × 阈值天数（默认 90，页面可改）；月度仓储费 = (可售 + 预留 + 不可售) × 单件体积 × 当月费率（按尺寸类别、月份区间）；超龄附加费 = Σ 各库龄分段件数 × 单件体积 × 与该分段重叠的库龄段费率（费率按亚马逊的库龄段维护，如欧洲 241–270 / 271–300 / 301–330 / 331–365 / 365 天以上，与页面分段重叠的部分按天数占比折算，`FbaHealthCalc.agedFee`）；建议 `FbaHealthAdvice`：有 365 天以上库存或超龄且没有销量 → 移除 / 弃置，冗余且超龄 → 降价清仓，冗余 → 站外推广，否则健康。单件体积与尺寸类别取「商品尺寸」按配送费分段匹配，没有尺寸不估算费用。汇总（`/summary`）折算本位币，并带出可索赔金额。仓储费费率 `ecom_fba_storage_rate`（按站点，月度：尺寸类别 + 月份区间；超龄：尺寸类别 + 库龄段；每立方英尺或每立方米）内置美国、德国、英国、日本站（见下方「费率来源与维护」），新租户由 `FbaTenantInitializer` 复制 |
| 移除订单 | `ecom_fba_removal` / `_item`，单号规则 `YC`（`FbaDocNos`）。类型 `FbaRemovalType`（退回 / 弃置），状态 `FbaRemovalStatus`：草稿 → 已提交（亚马逊没有开放创建移除订单的接口，在卖家平台按计划创建后填写移除订单号）→ 处理中 → 亚马逊已完成 → 已收货（退回收完），可取消。移除订单报告按 店铺 + 移除订单号 同步各 SKU + 库存状态（可售 / 不可售）的取消、已发、已弃置数量和移除费（卖家平台直接创建的自动建立）。**本地仓收货**（`POST /{id}/receive`）：良品从店铺平台仓调拨到退回仓、不良品调拨到不良品仓（各一张已确认的调拨单，物料数量 = 件数 × 多件装），不能超过已发数量（没有已发时按 申请 − 取消），可分多次。**弃置出库**（`/{id}/dispose`）：按已弃置数量从平台仓报废出库。移除费按报告记在单据上（店铺币种，按完成日期折算本位币）；实际扣费在平台结算中以「移除 / 弃置费」类型经费用分摊计入 SKU 成本（利润分析），这里不重复生成费用 |
| 索赔 | `ecom_fba_claim`，单号规则 `SP`，类型 `FbaClaimType`、状态 `FbaClaimStatus`（待提交 / 已提交 / 已赔付 / 已驳回 / 已忽略），`source_key` 保证同一来源只生成一次。自动识别（`POST /ecom/fba/claim/detect`，分类账上传后也自动执行）：仓库丢失（`ecom_fba_ledger` 调整原因 M / 5 的减少，同一 FNSKU 的找到 F 从最早的丢失开始冲抵，有未核对数量时取它）、仓库损坏（E / 6 / 7），截止 = 发生 + 60 天；入库短少（「货件对账」`ecom_fba_inbound_receipt` 中亚马逊实收少于发货件数，手工填写或调用 FBA Inbound API `getShipmentItemsByShipmentId` 同步），截止 = 签收 + 60 天；退货未退回（平台配送订单退货退款已退款超过 45 天，分类账中没有该订单的退货入库、也没有赔偿），截止 = 退款 + 120 天；已过截止日的不生成。估算单价 = 售价 × (1 − 佣金率)，退货按退款金额 ÷ 件数。赔偿报告写入 `ecom_fba_reimbursement`（店铺 + 赔偿编号 + SKU 去重），依次按 Case 编号、订单号、原因对应类型 + SKU / FNSKU 匹配待提交 / 已提交的索赔，匹配后为已赔付并累加赔付金额（本位币按批准日汇率）；赔付已在平台结算中以「赔偿」类型计入收入，不重复生成收入凭证 |
| 费用核查 | 商品尺寸 `ecom_fba_item_dim`（店铺 × SKU，cm / kg，三边按从大到小保存；手工维护或由预估 FBA 费用报告按报告单位换算带入，并保存亚马逊给出的分段与预估配送费作参考）。配送费分段 `ecom_fba_size_tier` + 费率 `ecom_fba_fee_rate`（按站点，英寸 / 磅或厘米 / 千克；各边、长度 + 围长、三边合计（`max_sides_sum`，日本站）、单件实重上限，体积重系数——取费率用的发货重量为实重与体积重的较大者；重量段下限不含、上限含，续重 = 超过起点的部分按单位向上取整 × 单价），内置美国、德国、英国、日本站（见下方「费率来源与维护」），计算见 `FbaFeeCalculator`。核查（`GET /ecom/fba/fee/audit`，默认最近 90 天）：结算明细「配送费」按 店铺 + 订单 + SKU 汇总（结算行没有 SKU 时按订单各 SKU 件数占比分摊）后除以订单行件数得每件实扣，与应收对比，每件多 0.05 以上为多收（`OVER`），另有 `UNDER`、`OK`、缺尺寸 `MISSING_DIMS`、无匹配费率 `NO_RATE`；勾选生成「多收配送费」索赔（同一 SKU 每月一次，截止 = 核查截止日 + 90 天）。`GET /quote` 试算 |

**权限**：`ecom:fbaHealth:list/sync/rate`、`ecom:fbaRemoval:list/add/edit/remove/receive/sync`、`ecom:fbaClaim:list/add/edit/remove/sync`、`ecom:fbaFee:list/edit`、`ecom:amzReport:list/add/remove`；电商运营全部，总经理只读，仓库管理员有移除订单的查看与收货 / 弃置出库。字典 310–319：`ecom_amz_report_type`、`ecom_amz_report_status`、`ecom_fba_advice`、`ecom_fba_removal_type`、`ecom_fba_removal_status`、`ecom_fba_disposition`、`ecom_fba_claim_type`、`ecom_fba_claim_status`、`ecom_fba_size_category`、`ecom_fba_storage_fee_type`（均为系统字典）。

**费率来源与维护**（`sql/init.sql` 末尾「第四轮：FBA 运营」两段，`builtin = 1`）：

| 站点 | 来源 | 配送费 | 仓储费 |
| --- | --- | --- | --- |
| 美国（US，USD） | 亚马逊美国站 2025 年 FBA 费率（非服装、售价 10–50 美元、非旺季） | 小号标准 / 大号标准 / 大号大件 / 超大件 4 段，体积重 ÷ 139 | 每立方英尺；超龄附加费 181–270、271–365 天按亚马逊各 30 天段的平均值 |
| 德国（DE，EUR） | 亚马逊 2025 年欧洲 FBA 费率表（2025-02-01 起执行），「DE Only」列 | 轻型 / 标准 / 大号 / 超大号信封、小包裹、标准包裹、小号大件、标准大件（轻 / 重 / 大）、超大件、重型大件，包裹与大件体积重 ÷ 5000 | 每立方米；超龄附加费 241–270 / 271–300 / 301–330 / 331–365 / 365 天以上（2025-02-15 起） |
| 英国（UK，GBP） | 同上，英国列 | 同德国 | 每立方英尺；同上 |
| 日本（JP，JPY） | 日本站 2025 年 4 月改定后的配送代行手数料（售价 1,000 日元以上一档）、在庫保管手数料与長期在庫追加手数料 | 小型、标准 1–4（标准 2–4 按三辺合計）、大型 1–8、特大型 1–4b，按实重 | 每立方米；超龄 271–300 / 301–330 / 331–365 / 365 天以上 |

未内置的规则：服装 / 鞋包 / 危险品 / 锂电池附加费、低价 FBA（欧洲）与售价 1,000 日元以下的优惠档（日本）、欧洲特殊大件、德国参加中欧计划（CEP，每件少 0.26 欧元）、旺季附加费、仓储利用率附加费、日本 365 天以上每件最低 20 日元（2026-04-15 起）。**维护**：平台调价时在「FBA 费用核查 → 尺寸分段与费率」修改分段与重量段费率、在「FBA 库存健康 → 仓储费费率」修改月度 / 超龄费率（按租户生效；内置行可直接修改）；需要的附加规则可另建分段（如参加 CEP 的德国站把各档减 0.26）。新版本的内置费率通过 `lemon-admin/src/main/resources/db/upgrade/` 升级脚本按 站点 + 分段编码 更新 `builtin = 1` 的行，不覆盖租户自建的行。欧洲、日本的费率按公开费率表和公开资料整理，启用前请与 Seller Central 的费率页面核对一次。

**需要用真实卖家账号核对**（见 `AmazonReportsClient` 类注释）：报告与 FBA 角色权限、分类账的日期范围上限、没有数据时报告返回 DONE 空文件还是 CANCELLED、各报告的实际表头与日期格式、新版入库接口创建的货件上 `QuantityReceived` 是否仍返回。

**演示数据**：`fba/demo/FbaDemoContributor`（order 120）基于亚马逊美国 / 德国 / 日本演示店铺，使用内置费率：平台仓 SKU 的尺寸（按结算实扣反推，约三分之一多收）、库存规划与 FBA 库存报告（超龄、冗余、滞销）、移除订单（草稿、已提交、处理中、待收货、已收货含不良品、弃置已出库、已取消）、库存分类账（丢失 / 找到 / 损坏）、货件短少、退货未退回、多收配送费索赔与各种处理状态、赔偿报告自动匹配，以及失败 / 已取消的报告任务。

亚马逊扩展与报关的演示数据：`customs/demo/CustomsFreightDemoContributor`（order 125）写入物料报关信息、四张报关单据（已放行、已申报、草稿）和三张货代询价单；`fba/inbound/demo/FbaInboundDemoContributor`（order 126）写入草稿、待分仓、待选运输、已完成的入库计划各一个，方案快照直接写入；`notify/demo/AmazonExtraDemoContributor`（order 135）由演示订单反推 60 天流量，并写入通知日志、多渠道配送单、德国站 VAT 发票、透明码与 A+ 页面。平台返回的内容直接写入，队列为停用，不使用定时任务会查询的状态，所以不会访问平台。

**测试**：集成测试 `EcomFbaTests`（本地桩服务模拟 LWA、createReport、getReport 轮询、getReportDocument 与 GZIP 文件；库龄 / 冗余 / 仓储费计算与按头程推算；移除订单同步、分批收货、不良品仓、弃置出库；索赔识别与赔偿匹配；费用核查与生成索赔；欧洲 / 日本站的试算、费用核查与仓储费；演示数据），单元测试 `FbaCalcTest`（TSV 解析、解码、配送费分段与续重、三边合计与实重判断、先进先出库龄、仓储费、超龄附加费按库龄段折算、建议、赔偿原因映射）。

### 亚马逊结算报告

`fba/service/AmzSettlementService`（解析 `AmzSettlementFile`、类型识别 `AmzSettlementTypes`），报告类型 `GET_V2_SETTLEMENT_REPORT_DATA_FLAT_FILE_V2`。亚马逊按结算周期自动生成，不能调用 createReport：用 `getReports`（reportTypes + marketplaceIds + createdSince）列出后下载。

- **拉取**：定时任务 `ecom.amzSettlementSync`（每天 06:10，参数 `days=30`）处理还没处理过的报告，失败的（如缺汇率）每天重试；「平台结算 → 从亚马逊拉取」（`POST /ecom/settlement/amazon/sync/{storeId}`）列出最近 90 天，另外会重新导入结算单已被删除的报告——补充费用映射后，删除未确认的结算单再拉取即可按新映射导入。处理过的报告按报告 ID 记在 `ecom_amz_report`，结算编号存 `ref_no`。也可上传文件（`POST /ecom/settlement/amazon/upload`，或「亚马逊报告 → 上传」）。权限 `ecom:settlement:import`。
- **解析**：首行汇总行取结算编号、周期、币种、`total-amount`，其余为明细。金额按站点格式：文件中有「逗号 + 1～2 位小数」的金额时按小数逗号（欧洲站），否则逗号为千分位；日期支持 `yyyy-MM-dd`、`yyyy/MM/dd`、`dd.MM.yyyy`，`a/b/yyyy` 按文件中大于 12 的数字判断日月。
- **类型**：按费用映射从具体到一般匹配：`transaction-type/amount-type/amount-description`、`transaction-type/amount-description`、`amount-type/amount-description` → `amount-description` → `amount-type` → `transaction-type`（订单、退款类交易不用）。`Principal`、`Shipping` 等只有 amount-type 为 `ItemPrice` 时才是订单收入（促销、多渠道配送中也有同名描述），退款类交易中记为退款。预留金为 `RESERVE`，税与代收代缴税为 `MARKETPLACE_TAX`。没有匹配的记为 `OTHER`，`raw_type` 保存为可以直接用来新增映射的写法（如 `ItemFees/XxxFee`），并列在报告任务的说明中。
- **写入与核对**：经 `EcomSettlementService.importRows` 生成结算单；同一店铺的同一结算编号不重复导入；明细写明的站点都不是店铺站点时不导入（欧洲统一账号）。明细合计与 `total-amount` 不一致时仍导入，差额写在报告任务说明和结算单备注中。

需要真实账号核对：各站点实际的日期格式、`marketplaceIds` 过滤对欧洲统一账号的效果、内置映射没有覆盖的费用类型。测试 `EcomAmzReportsTests`。

### 野莓 Wildberries

代码：`ecom/connector`（`WildberriesConnector` 订单 / 发货 / 库存 / 商品、`WbApi` 接口调用与限流、`WbToken` 令牌解析、`WbItems` 商品编码与价格）、`ecom/publish/connector/WildberriesPublishConnector`、`ecom/cs/connector/WildberriesCsConnector`、`ecom/wb`（供货单、销售报告、定时任务，接口 `/ecom/wb/*`）；前端 `views/ecom/wb-supply`、`api/ecom/wb.js`、语言包 `ecomWb.js`。官方文档：中国门户 https://dev.wildberries.cn ，俄罗斯门户 https://dev.wildberries.ru 。按公开文档实现，**尚未用真实账号联调**，需要核对的点见各类注释。

**店铺配置**：
1. 野莓后台「设置 → API 集成 → 创建令牌 → 手工集成」，类型选**个人令牌**（基础令牌的统计接口 2～3 小时才能调用一次，且不能取销售报告），访问级别「读写」，勾选 内容、价格与折扣、Marketplace、统计（必需），评价与问题、买家聊天（客服）、财务（销售报告）按需勾选
2. 新建店铺：平台「野莓」，站点「俄罗斯」，**币种与野莓后台的结算币种一致**（中国公司一般为人民币），时区 Europe/Moscow；填写 API 令牌，有多个 FBS 仓库时填写仓库 ID。平台配送（FBW）订单要设置平台仓
3. 「测试授权」检查令牌的类别、读写权限与币种
4. 令牌 180 天有效、不能续期，定时任务 `ecom.wbTokenRemind`（每天 09:00）在到期前 14、7、3、1 天和到期后提醒店铺负责人

| 内容 | 说明 |
| --- | --- |
| 域名与限流 | 按令牌中的注册国家选择域名：中国账号 `*.wildberries.cn`，其他 `*.wildberries.ru`。限流按响应头 `X-Ratelimit-Remaining`、`X-Ratelimit-Retry` 等待，等待过久时直接报错、期间不再请求平台 |
| 商品编码 | 平台 SKU = 货号（vendorCode），有尺码的为「货号-尺码」；platformItemId = 尺码 ID（chrtID），parentItemId = 商品编号（nmID） |
| 订单粒度 | 一个装配任务固定一件商品、单独贴标、可单独取消，本地一个任务一张订单，不按购物车合并。平台订单号取 rid（统计、结算、聊天接口中的 srid），任务号在订单行和备注中 |
| FBS | 按创建时间查询，定时同步回看 7 天更新状态；没有买家地址（按「平台没有返回收件地址」提示，不拦截） |
| FBW | 取统计接口（延迟约 30 分钟），买家买断后记为已发货并从平台仓出库，之前为待发货（平台没有已发货状态，拒收率较高）；统计接口被限流时先保存 FBS 订单，下次继续 |
| 金额 | 卖家折扣后的价格（不是买家实付），与销售报告同一口径；刚下单、还没有统计数据的取 salePrice 并按平台的换算关系折成卖家币种 |
| 发货 | 订单发货后自动加入属性相同的未交付供货单（没有时新建）。一批装完后在「订单管理 → 订单处理 → 野莓供货单」打印订单贴纸、交付、打印供货单二维码；缺少标识码时列出任务号，箱子、交货方式要在野莓后台设置 |
| 销售报告 | 定时任务 `ecom.wbSettlementSync`（每天 06:40，参数 `days=30`）或「平台结算 → 从平台拉取 → 从野莓拉取」（一次最多 2 份，平台每分钟只能取一份）导入每周报告，每份报告一张结算单。销售拆为订单收入与佣金，两者之和等于平台应付；明细中没有的仓储费等按汇总补足；合计与平台应付总额不一致时写入备注。费用按「费用映射」识别，删除未确认的结算单后会重新导入 |

**未接入**：DBS、DBW、EDBS、到店自提（中国门户没有开放），买家退货申请，广告，平台仓库存。订单贴纸没有接入包裹打单（物流商接口拿不到平台订单号）。

权限：`ecom:wbSupply:list`、`ecom:wbSupply:deliver`，拉取报告沿用 `ecom:settlement:import`。测试：`WildberriesConnectorTest`、`WildberriesPublishConnectorTest`、`WildberriesCsConnectorTest`、`EcomWildberriesTests`。

### 流量转化

「运营管理 - 数据分析 - 流量转化」（菜单 600，`ecom:traffic:list`，同步 `ecom:traffic:sync`）。代码在 `modules/ecom/traffic`（Mapper 由 `TrafficMapperConfig` 登记，XML 在 `mapper/ecom/traffic/`），前端 `views/ecom/traffic`、`api/ecom/traffic.js`、语言包 `ecomTraffic.js`。

- **数据**：报告 `GET_SALES_AND_TRAFFIC_REPORT`（JSON，`dateGranularity=DAY`、`asinGranularity=CHILD`）。其中 ASIN 数据是整个请求范围的合计、没有日期，因此每天单独创建一份报告。`ecom_traffic_daily` 按 店铺 × 日期 × 子 ASIN 保存，`asin` 为空的行是全店合计；同一天重复处理时整天覆盖。上传多天范围的报告只写全店按天数据。日期是站点当地日期。
- **同步**：定时任务 `ecom.amzTrafficSync`（每天 07:30，参数 `days=5,delay=2`）重取到 2 天前为止的最近 5 天（数据约延迟 2 天且会回刷）；页面「同步流量数据」一次最多 60 天，任务排队提交。
- **口径**：

| 指标 | 口径 |
| --- | --- |
| 访客数 / 浏览量 | 报告的 `sessions` / `pageViews`。不带关键字时取全店合计行（访客数跨 ASIN 去重，小于各 ASIN 之和）；按关键字或 ASIN 查询时为各 ASIN 之和 |
| 转化率 | 订购件数 ÷ 访客数（同 `unitSessionPercentage`），多天时用合计重新计算 |
| 购买按钮赢得率 | 报告的 `buyBoxPercentage`，多天、多 ASIN 时按浏览量加权 |
| 订购销售额 | `orderedProductSales`；总览按日期所在月汇率折算本位币（没有汇率的币种不计入并提示），明细为店铺币种 |
| 自然流量占比 | (访客数 − 广告点击) ÷ 访客数，不小于 0。广告点击取广告日报。估算值：同一访客 24 小时内多次点击广告只算一个访客，会低估自然流量 |
| 自然订单占比 | (订购商品笔数 `totalOrderItems` − 广告订单数) ÷ 订购商品笔数；广告订单按归因窗口统计，可能含其他日期的点击 |
| 系统订单件数 | 系统中的平台订单（不含已取消），按店铺时区的下单日，用来核对订单是否同步完整 |
| 环比 | 紧挨在前、同样天数的区间；数量与金额为增长率，比率为相差的百分点 |

广告与系统订单只统计有流量数据的 店铺 + 日期，没有 ASIN 的按平台 SKU 对应的在线商品取 ASIN。

**平台仓库存同步**：FBA 库存报告（`GET_FBA_MYI_UNSUPPRESSED_INVENTORY_DATA`）写入 `ecom_fba_inventory` 时，在同一事务中更新 `ecom_platform_stock`（可售、入库中 = 处理中 + 已发货 + 接收中、预留、不可售、快照日期）；已有更新日期的快照不覆盖，报告中没有的 SKU 保留原快照。「平台仓库存 → 从平台同步」（`POST /ecom/platform-stock/sync/{storeId}`，`ecom:platformStock:sync`）创建报告任务，`ecom.fbaDailySync` 每天自动同步。

### FBA 入库计划

在系统内完成亚马逊建货件，不用去卖家后台。代码在 `modules/ecom/fba/inbound`（子包结构同 `fba`，Mapper 由 `FbaInboundMapperConfig` 扫描，XML 在 `mapper/ecom/fba/inbound/`），前端 `views/ecom/fba-inbound`（列表 + 分步向导子页 `PlanWizard`），接口 `api/ecom/fbaInbound.js`，语言包 `ecomFbaInbound.js`。菜单「物流管理 → 头程物流 → FBA 入库计划」（610）。对接 Fulfillment Inbound API v2024-03-20（`FulfillmentInboundClient`），箱标用仍保留的 v0 `getLabels`，接收数量用 v0 `getShipmentItemsByShipmentId`。

**状态**（`FbaPlanStatus`）：草稿 → 已建计划 →（待装箱 → 已装箱）→ 已分仓 → 已确认运输 → 已完成；草稿、已取消可删除。每个操作允许的状态写在 `FbaPlanOpType` 中。

| 步骤 | 接口 | 说明 |
| --- | --- | --- |
| 建计划 | listPrepDetails、setPrepDetails、createInboundPlan | 手工新建，或由已确认的发货计划（未生成货件的件数）、头程货件草稿生成；同一来源同时只能有一个进行中的计划。「查询备货要求」按亚马逊的限制更新备货 / 贴标负责方；没有分类的新品先设置备货分类。提交时保存发货地址快照（`ecom_fba_ship_from` 可维护多个，可对应发货仓） |
| 装箱 | generate / list / confirmPackingOption、setPackingInformation | 按装箱组填写各箱（编辑复用头程货件的 `InboundBoxModal`），全部装完、有尺寸和重量才能提交。也可跳过，分仓后按货件装箱。系统内统一 cm / kg，美国站换算为英寸 / 磅提交（`FbaUnits`）。来源头程货件已有装箱时自动带入 |
| 分仓 | generate / list / confirmPlacementOption | 比较各方案的入库配置费和目的仓；确认后不可更改 |
| 运输 | generate / list / confirmTransportationOptions、generate / list / confirmDeliveryWindowOptions | 每个货件选自选承运商或亚马逊合作承运商（显示报价），方案的 preconditions 含 `CONFIRMED_DELIVERY_WINDOW` 时必须先确认送仓时间窗；一次确认全部货件 |
| 完成 | updateShipmentTrackingDetails、getLabels、getShipmentItems | 为每个亚马逊货件生成头程货件草稿（FBA 货件号、承运商、目的仓、明细、装箱），之后沿用头程货件的发运 / 签收，本功能不动库存；回传运单号（小包裹逐箱、零担等填货运单号）、下载箱标、同步接收数量（同时更新「货件对账」） |

**异步操作**：写操作都返回 operationId。`FbaInboundOpService` 先在事务中锁定计划、登记操作（`ecom_fba_plan_op`）并在计划上记下执行批次 `running_batch`，再调接口，因此重复点击、多人操作只会提交一次；按货件的操作（送仓时间窗）一批多个，全部结束才释放。结果由页面每 3 秒刷新（`POST /{id}/refresh`）和定时任务 `ecom.fbaInboundPoll`（每分钟）查询，成功后取回方案保存为快照（`ecom_fba_plan_option`，JSON）并推进状态；失败时显示亚马逊返回的 operationProblems，状态不变，可修改后重试。关闭页面、重启服务后从当前步骤继续。

**结果未知**：接口返回 5xx、网络中断，或 2 小时没有结果时，操作记为 `UNKNOWN`（4xx 为明确失败）。下一次提交前自动按亚马逊的实际状态核对：建计划按「计划号 + 名称」查找并比对商品，已建好就采用；其他步骤按 getInboundPlan 中已接受的方案推进并提示重新确认。在卖家后台继续操作过时，用「与亚马逊核对」（`/{id}/reconcile`）同步。

**产生费用的操作**：确认装箱方案、分仓、运输时前端二次确认并显示金额，请求带上用户确认的金额，后端与快照比对，不一致或方案过期（以接口返回的失效时间为准，一般约 24 小时）时拒绝。入库配置费、合作承运商运费只记在计划上（原币），实际扣费在平台结算中入账，不写入头程货件的费用，避免重复。

**头程货件**（`FbaInboundFinishService`）：来源为发货计划时经 `EcomShipmentPlanService.generate` 生成；来源为头程货件且仍是草稿时改写为第一个货件、其余另外生成；来源已发运且被分成多个货件时不再生成（会重复扣库存），需手工关联内容一致的头程货件。头程货件取消或删除后可再次生成。取消计划时已发运的不允许取消，草稿保留并清空 FBA 货件号。

权限 `ecom:fbaInbound:list/add/edit/remove/submit/confirm/cancel/generate/address/track`，确认分仓与运输（`confirm`）单独授权；电商运营全部，总经理只读。单号规则 `FBJ`。定时任务另有 `ecom.fbaInboundReceipt`（每天 5:40 同步接收数量，最近 180 天未结束的货件）。字典 410–419。

**没有支持**：托盘 / 货运等级信息（因此拿不到合作承运商的零担、整车报价，自选承运商不受影响）、确认运输后修改货件内容、自约送仓时段（MX、BR、EG、SA、AE、IN）、印度站的税务信息和指定仓库。

**需要用真实卖家账号核对**：见 `FulfillmentInboundClient` 类注释（角色权限、尺寸重量单位、preconditions 取值、箱号返回方式、箱标参数）。

**测试**：`EcomFbaInboundTests`（桩服务模拟异步接口）：完整流程、跳过装箱与拆分来源货件、操作失败后重提、结果未知时核对、重复提交、金额与过期校验、取消、升级脚本与 init.sql 一致。

### 运营监控与团队

代码在 `modules/ecom/oper`（Mapper 单独登记 `OperMapperConfig`，XML 在 `mapper/ecom/oper`），前端 `views/ecom/asin-monitor`、`promotion`、`ops-target`、`ops-performance`、`store-auth`，接口 `api/ecom/oper.js`，语言包 `ecomOper.js`，菜单在电商的「运营」分组（989，页面 540–544）。竞品价格与自动调价属于「刊登与定价」，这里只做非价格的监控。

| 功能 | 说明 |
| --- | --- |
| ASIN 监控 `/ecom/asin-monitor` | 监控自己的商品（必须属于店铺，可关联在线商品）和竞品（可对标自己的商品，不属于店铺）：平台 + 站点 + 商品 ID 唯一。每天一条快照（`ecom_monitor_snapshot`，同一天覆盖）：BSR 大类 / 小类排名、评分、评论数、在售卖家数（大于 1 为有跟卖）、售价、标题、主图、五点、上下架。来源：平台接口（`MonitorConnector`，已实现亚马逊 `AmazonCatalogMonitorConnector`：Catalog Items API 2022-04-01 取排名、属性、图片，Product Pricing getItemOffers 取在售卖家数与 Buy Box 价；SP-API 不提供评分与评论数），任务 `ecom.monitorFetch` 每天 07:10 取数，取数用监控指定的店铺授权，没有指定时取同平台同站点任一有授权的店铺；其他平台手工录入或 Excel 导入。详情页看 30–180 天的排名、评分 / 评论数、卖家数 / 售价趋势 |
| 变化预警 | 快照与上一次快照比较（`MonitorAlertRules`）：大类排名变差超过监控设置的百分比（默认 30%）、评分下降达到设置值（默认 0.1）、在售卖家数增加（新增跟卖）、标题 / 主图 / 五点被改、在售变下架。预警（`ecom_monitor_alert`）同一监控同一天同一类型一条，同一天重新取数时未处理的重新计算、已处理 / 忽略的不再生成；最近两天的新预警发站内消息（预警类别）给通知人，为空时发店铺负责人 / 创建人，都没有时发给有「处理预警」权限的用户，消息链接到预警页 |
| 促销管理 `/ecom/promotion` | 促销类型是业务字典 `ecom_promo_type`（优惠券、秒杀、Prime 专享折扣、虾皮折扣、TikTok 闪购、店铺满减、直降等）。草稿 → 生效 → 取消，草稿或已取消的可删除；进行阶段（未开始 / 进行中 / 已结束）按时间计算。参与 SKU 按店铺在线商品带出平台商品 ID 与原价，促销价与折扣互算；不登记 SKU（全店满减、店铺券）时按店铺全部订单统计。活动费用（秒杀费、优惠券费，店铺币种）按开始日所在月汇率折算本位币。推送平台（`PromotionConnector`）：虾皮 `ShopeeDiscountConnector`（add_discount + add_discount_item，取消时未开始的 delete_discount、进行中的 end_discount），TikTok `TikTokPromotionConnector`（创建限时价活动 + 添加 SKU，取消时 deactivate）；推送过的活动不能修改，失败原因记在活动上。促销日历是按月的甘特图 |
| 效果分析 | 活动前 / 中 / 后各取活动天数（向上取整）对比参与 SKU 的订单数、件数、销售额（行金额 × 订单汇率）、利润（订单利润按行金额分摊），活动期利润扣除活动费用；未结束的时段统计到当前，增长按日均计算；费用回报率 = (活动期利润 − 按活动前日均推算的利润 − 费用) ÷ 费用；另有每日走势与按 SKU 的对比 |
| 运营目标 `/ecom/ops-target` | 按月为店铺 / 运营人员设置销售额、利润、订单数目标（`ecom_ops_target`，本位币，月份 + 对象唯一），表格中参考上月实际直接录入，三项都为 0 时删除，可复制上月（已设置的不覆盖）。达成率按店铺、按负责人（运营人员目标对比其负责店铺的合计）、按平台（店铺目标合计），显示时间进度，低于进度标橙 |
| 运营绩效 `/ecom/ops-performance` | 按店铺负责人汇总其负责店铺：订单数、销售额、利润、利润率、广告花费与 ACOS（广告日报按期初所在月汇率折算）、退货单数与退货率、差评数（1–2 星），按销售额排名；整月查询时带运营人员的销售额目标与达成率 |
| 店铺授权 `/ecom/store-auth` | 店铺数据权限：可以把店铺授权给多个用户（`ecom_store_member`，岗位为业务字典 `ecom_store_member_role`：运营、客服、助理），按店铺维护成员或按用户勾选店铺。用户可见的店铺 = 负责的店铺 + 被授权的店铺，在电商各页面（订单、包裹、在线商品、退货、结算、回款、广告、客服会话、评价、工单、补货、预测、利润报表、监控、促销……）只能看到这些店铺的数据，店铺下拉（`StoreSelect`）也只列可见店铺；超级管理员和全部数据权限的角色不受限制。实现见「数据权限」：接口执行期间由切面设置范围、MyBatis 拦截器自动给带 `store_id` 的电商表加条件，各 Service / XML 不用逐个处理；授权修改后下一个请求即生效。不属于店铺的数据（竞品监控、全部店铺适用的规则、运营人员目标）所有电商用户可见 |

- 演示数据（order 150–153）：三个运营演示账号互相授权部分店铺；亚马逊美 / 德 / 日站销量最高的 ASIN 与竞品、虾皮 / TikTok 商品的 60 天快照与各类预警（较早的已处理 / 忽略）；各店铺不同类型、不同状态的促销（已结束的放在参与 SKU 销量最高的一段，效果分析有明显增长；虾皮活动为已推送）；最近 3 个月、本月、下月的店铺与运营人员目标。
- 测试：`EcomOpsTests`（快照与预警规则、导入、亚马逊接口取数与虾皮推送用本地桩、促销效果统计、目标达成与绩效、店铺数据权限：分配了部分店铺的用户在订单、在线商品、评价、监控、促销等接口只能看到这些店铺，收回授权立即生效）、`MonitorAlertRulesTest`（单元测试）。
- 需要真实账号核对的点写在各连接器的类注释中（亚马逊 Catalog / Pricing 角色与限速、虾皮折扣活动的时间与价格校验、TikTok 闪购需报名平台活动等）。

### 海外仓

对照领星 / 马帮的海外仓模块：对接第三方海外仓（谷仓、万邑通、4PX 海外仓），头程到海外仓的入库单、一件代发出库、退件入库、海外仓之间 / 与本地仓之间的调拨、库存同步与差异调整、海外仓费用入账。代码在 `modules/ecom/owh`（子包 `connector`、`service`、`controller`、`entity`、`mapper`、`dto`、`model`、`demo`，Mapper 由 `OwhMapperConfig` 单独扫描，XML 在 `mapper/ecom/owh/`），前端 `views/ecom/owh-account`（含 SKU 映射 `SkuTab.vue`）、`owh-stock`、`owh-inbound`、`owh-outbound`、`owh-return`、`owh-transfer`、`owh-fee`（共用筛选 `owh-stock/OwhFilters.vue`、辅助 `owh-outbound/owh.js`），包裹 / 订单详情中的组件在 `components/ecom/owh`，接口 `api/ecom/owh.js`，语言包 `locales/<语言>/ecomOwh.js`。菜单在电商的「海外仓」分组（988，页面 520–527）。

**在途调拨的收货归属**：头程货件、海外仓调拨生成的在途调拨单，以及被海外仓入库单（来源为在途调拨单，未取消）关联的调拨单，只能在来源单据中收货（签收、按实收登记差异）。wms 定义 `TransferReceiveOwner`（业务模块声明自己管理的调拨单 → 来源说明），电商的实现是 `EcomTransferReceiveOwner`；仓库「调拨单」的列表 / 详情返回 `receiveOwner`（前端隐藏「收货」并显示「由 X 生成，请到该单据中收货」），`POST /wms/transfer/{id}/receive` 拦截并提示（`wms.error.transferReceiveAtSource`）；来源单据调用 `WmsStockDocService.receiveBySource`。

**海外仓即「映射了服务商仓库代码的系统仓库」**：不新增仓库类型，ERP 中海外仓仍是一个 `wms_warehouse`，库存、成本、出入库单照常；映射表决定它属于哪个服务商账号的哪个仓库。SKU 按账号的 **SKU 映射**（`ecom_owh_sku`，物料与服务商 SKU 一对一）转换，没有映射的物料按物料编码（`EcomOwhSkuService`）。

| 功能 | 说明 |
| --- | --- |
| 连接器 SPI | `owh/connector/OwhConnector`（与 `ChannelConnector`、`CarrierConnector` 相互独立，由 `OwhRegistry` 按 `OwhProvider` 查找）：`info()` 声明授权字段（复用 `CarrierField`）、正式 / 测试地址、能力 `OwhCapability`；`warehouses`、`products`（物流产品）、`inventory`（可用 / 在途 / 锁定，内部分页取完）、`createInbound` / `queryInbound`（状态 + 各 SKU 收货数量）、`createOutbound` / `queryOutbound`（状态 + 运单号 + 承运商）/ `cancelOutbound`（返回已取消或已提交截单）、`fees`（按日期区间）、`createReturn` / `queryReturn`（退件：良品 / 不良品数量）、`createTransferOut` / `queryTransferOut`（调拨出库，默认同出库单，万邑通为 2B 整箱出库，4PX 为其他出库 O）、`cancelInbound` / `cancelReturn`（取消已推送未收货的入库单 / 退件单，默认抛出 `ecom.error.owh.cancelUnsupported`，能力 `CANCEL_INBOUND` / `CANCEL_RETURN`）、`findInbound` / `findOutbound` / `findReturn`（按参考号查找服务商已有的有效单据）。**防重复**：创建接口超时时服务商可能已经创建，`EcomOwhSupport.createOnce` 在创建失败后、以及重推以前失败过的单据之前先按参考号查找，已存在时直接关联。数据结构在 `OwhData`，服务商状态归一到 `OwhInboundStatus` / `OwhOutboundStatus`，费用名称按关键字归一到 `OwhFeeType`（`OwhMaps.feeType`）；HTTP 与 JSON 读取在 `OwhHttp`，错误统一为 `ecom.error.owh.*`。调用方保证不在数据库事务中调用 |
| 已实现的服务商 | **谷仓** `GoodcangConnector`：OMS 开放接口 `/public_open/<模块>/<方法>`，请求头 `app-key` / `app-token`，V1 返回 `ask = Success`、费用流水（V2）返回 `code = 0`；创建入库单、出库单时 `verify = 1` 直接提交审核（否则停在草稿）；取消返回 `cancel_status` 2 拦截成功、3 拦截失败；仓租取按 SKU 的仓租明细。**万邑通** `WinitConnector`：`/openapi/service` 统一入口，用户签名 `sign`（两端为 token）与应用签名 `client_sign`（两端为 client_secret），授权需要万邑联账号、token、应用 Code、Client ID、Client Secret，`data` 字段按名称排序且不含空值；推送入库单另需头程产品编码；作废出库单后要再查状态，`VO` 才是已作废；费用每次最多查 2 天。**4PX 海外仓** `FourPxFb4Connector`：与 4PX 物流商相同的网关与 MD5 小写签名（公共参数在查询串），列表接口必须带创建时间区间（出库最长 30 天、入库 90 天，逐段往前查），状态 `E` 是异常而不是取消；费用只能逐单查询，没有仓租接口。三家都按官方文档实现、尚未用真实账号联调，需要核对的点写在各类注释中 |
| 账号与映射 | `ecom_owh_account`：编码、名称、服务商、**自动同步**（`auto_sync`，关闭后定时任务都跳过该账号的库存、费用、出库、入库、退件、调拨，只能手工操作；演示 / 测试账号关闭）、授权（`CredentialCipher` 加密，只写不读，详情只返回 `hasCredentials`，保存时留空不修改，`DELETE /{id}/credentials` 清除）、测试环境、自定义接口地址、费用币种（服务商返回的费用没有币种时使用）、最近库存 / 费用同步时间与失败原因；「测试授权」拉取仓库列表。有入库 / 出库单的账号不能删除、不能更换服务商。`ecom_owh_warehouse` 仓库映射：系统仓库（唯一）→ 服务商仓库代码（可从服务商实时拉取仓库列表选择）、默认物流产品、**自动推送**（审核后由定时任务推送）、**不良品仓**（退件质检不良的转入，为空时报废出库）、收货地址（联系人、电话、州、城市、邮编、地址，海外仓之间调拨时作为收件信息）、状态；有单据的映射不能删除 / 改仓库。`ecom_owh_product` 物流产品：从服务商拉取（新增、更新名称，服务商已没有的停用），可设置**对应的物流渠道**与承运商名称（回传平台用） |
| SKU 映射 | `ecom_owh_sku`（账号 + 物料唯一、账号 + 服务商 SKU 唯一），在账号的「SKU 映射」标签页维护（`/ecom/owh/account/{id}/skus`，权限 `ecom:owhAccount:mapping`）。推送入库 / 出库 / 退件 / 调拨时物料转为服务商 SKU；库存、费用、收货结果中的服务商 SKU 先按映射、再按物料编码识别物料（已映射到其他 SKU 的物料不再按编码识别） |
| 库存同步与差异 | `ecom_owh_stock`（映射 × SKU 保留最近一次，服务商已没有的 SKU 删除）：定时任务每 2 小时或手工同步，SKU 按物料编码匹配物料（匹配不到的标「未匹配物料」）。列表并列显示 海外仓可用 / 在途 / 锁定、ERP 账面（系统仓库现存量）、ERP 在途（调入该仓库的在途调拨），**差异 = 海外仓（可用 + 锁定）− ERP 账面**（锁定的是已推送未出库的订单，ERP 中还在库），可只看差异。选中行「按海外仓调整」（`ecom:owhStock:adjust`）：按仓库汇总，盘盈生成一张其他入库、盘亏一张其他出库（已确认，来源单号 OWH-时间，收发类别「其他」） |
| 入库（头程到海外仓） | `ecom_owh_inbound` / `_box` / `_item`，单号规则 `OWI`（`EcomOwhDocNos`）。从调入仓是海外仓的**头程货件**（草稿 / 审批中 / 已发运）或**在途调拨单**生成（`GET /ecom/owh/inbound/sources` 列出可用来源，同一来源只能有一张有效入库单）；装箱取货件的装箱信息（箱内平台 SKU 件数按货件明细的 数量 ÷ SKU 件数 折算为物料数量，折算不一致或没有装箱时全部放在第 1 箱），箱唛号 = 入库单号-三位箱号。草稿可修改头程承运商、运单号、运输方式、预计到仓和装箱（各物料合计必须与来源一致）→ 推送（ASN：参考号为入库单号，按箱 × SKU）→ 定时（每小时）/ 手工同步状态与各 SKU 收货数量（已推送 → 收货中 → 已收货）→ **收货完成后 ERP 签收来源单据**：货件调用 `EcomInboundService.receive`、调拨单调用 `WmsStockDocService.receive`，在途转为海外仓可用（日期取服务商完成日期，早于来源日期时取来源日期；货件还没发运时记录原因，发运后下次同步再签收）。实收少于发货数量时仍整单签收，差异在「海外仓库存」中调整 |
| 出库（一件代发） | `ecom_owh_outbound`，单号规则 `OWO`。审单规则（或店铺默认发货仓）把发货仓指定为海外仓的订单审核后照常生成包裹，但**不在本地打单**：`EcomPackageService` 申请运单号时由 `OwhPackageGuard` 拦截（提示推送海外仓），已推送的包裹不能直接取消，平台取消了已推送的订单时订单挂起、不关闭，由人工到「海外仓出库」取消。「海外仓出库」的**待推送**标签页列出海外仓的待打单包裹，「推送海外仓」（包裹打单页面也可以）：物流产品按 指定 → 包裹物流渠道对应的产品 → 仓库映射的默认产品，出库单按物料汇总（SKU = 物料编码，申报价值 = 售价 × 件数），参考号为包裹号；失败记为**推送失败**并显示原因（同一包裹复用记录、记推送次数），可重推。定时任务每 15 分钟自动推送（映射开启自动推送、从未推送过的包裹）并同步处理中的出库单：服务商已出库且返回运单号 → 包裹写入承运商、运单号、运费（出库单已同步的操作费 + 尾程运费），按现有流程发货（逐单生成销售出库、成本、订单已发货，事务提交后回传平台）→ 已发货；发货失败（如 ERP 库存不足）保持已出库并记录原因，下次同步重试；包裹已在打单页面手工发货的直接记为已发货。**取消 / 截单**：推送失败的先按参考号确认服务商没有创建（已创建的一并作废，服务商暂时不可用时不能取消），再取消；已推送 / 截单中的调用服务商取消，服务商已开始作业时为截单中，之后同步结果；取消后包裹回到待推送，可选同时取消包裹（订单回到待审核）。包裹列表增加「海外仓出库」列（`GET /ecom/owh/outbound/by-packages`），订单详情显示该订单的海外仓出库单（`by-order/{orderId}`） |
| 退件 | `ecom_owh_return` / `_item`，单号规则 `OWR`。从**退回仓库是海外仓**、待处理的退货退款单（`ecom_return`）生成（`GET /ecom/owh/return/sources`，同一退货单一张有效退件单），明细为物料数量（多件装折算、组合商品拆为组件），可填买家寄回的承运商与运单号 → 推送 → 定时（每小时）/ 手工同步收货质检结果（各 SKU 良品 / 不良品）→ **收货完成后 ERP 退货入库**：调用现有 `EcomReturnService.receive`（销售退货、红字应收、冲减订单成本，全部入海外仓），不良品再转入映射的不良品仓（已确认的普通调拨）或报废出库（`SCRAP`），单号记在 `defect_doc_no`；入库失败记录原因、下次同步重试。三家服务商都有退件接口（谷仓 `return_order/*`、万邑通 `rma.returnGoodsOrder.*`、4PX `re.grs.*`），推送时带上原出库单在服务商的单号与寄件人；万邑通只接受由它发出的订单的退件 |
| 海外仓调拨 | `ecom_owh_transfer` / `_item`，单号规则 `OWT`。海外仓之间、海外仓与本地仓之间（两个都是本地仓提示用库存调拨）。**提交**：调出仓是海外仓时向调出服务商推送调拨出库单（B2B 出库，收件人为调入仓地址：海外仓取映射的收货地址，本地仓取仓库地址）→ 调出仓处理中；调出仓是本地仓时直接生成 ERP 在途调拨单 → 在途。**同步**：调出服务商已出库 → 生成并确认 ERP 在途调拨单（来源单号为调拨单号，记运单号）→ 在途；调入仓是海外仓时由在途调拨单生成海外仓入库单（来源为调拨单，调入账号开启自动同步时立即推送，否则草稿，同步调拨单时推送），入库单收货完成、ERP 调拨收货后（入库单签收事件 `InboundReceivedEvent`）调拨单为已收货；调入仓是本地仓时「确认收货」调拨收货。**取消**：草稿直接取消，调出仓处理中的取消调出服务商的出库单（服务商已开始作业时提交截单，之后同步结果） |
| 推送后取消 | 已推送、服务商还没有收货的入库单 / 退件单可以「取消」：调用服务商取消接口（事务之外），成功后为已取消。谷仓（`inbound_order/del_grn`、`return_order/discard`）、万邑通（`winit.wh.inbound.voidOrder`、`rma.returnGoodsOrder.voidOrder`）、4PX（`fu.wms.inbound.cancel`、`re.grs.rma.cancel`）两种都支持；没有取消接口的服务商页面显示「标记已作废」，到服务商后台作废后再标记（`POST /{id}/void`，只改本地状态，备注作废原因）。取消 / 作废后 ERP 来源单据保持原状态（头程货件 / 调拨单仍在途、退货单仍待处理），可以重新生成并推送；调入海外仓的调拨单在入库单被取消后，同步时由同一张在途调拨单重新生成入库单。已开始收货的不能取消 |
| 按实收收货与收货差异 | `ecom_owh_diff`（`EcomOwhDiffService`），页面「收货差异」（527）。入库单、退件单、调拨单都按**实收**收货，实收与单据数量不一致的物料逐条记录（单据数量、实收、差异、原因、关联单据），差异出入库单号记在差异上：**入库单 / 调拨单**——ERP 的在途调拨只能整单收货（保证在途存货金额、凭证一致），所以整单收货后同时把短少数量其他出库（收发类别其他，备注「差异出库待处理」）、溢收数量其他入库，收货仓库存等于实收；入库单的实收同时写回头程货件明细的已收数量，差异关联头程货件；调入本地仓的调拨「确认收货」时逐物料填写实收与差异原因。**退件单**——收货前把 ERP 退货单各行改为实收件数（单品按多件装折算，组合商品按各组件能凑成的整套数，凑不成整套的零散组件其他入库），销售退货、红字应收、冲减成本只按实收，全部没收到时不入库（退货单保持待处理）。**处理**（`POST /ecom/owh/diff/{id}/handle`，权限 `ecom:owhDiff:handle`）：短少的「确认损耗」（必须有原因；调拨为调出方损耗，入库为头程货件损耗，差异出库保留）或「找回补收」（补收数量其他入库到收货仓），溢收的「确认溢收」；各单据详情显示自己的差异 |
| 费用 | `ecom_owh_fee`（账号 + 服务商流水号唯一，没有流水号时按内容取摘要）：定时任务每天同步最近 7 天，或按账号、日期区间手工同步；本位币按费用日期所在月的汇率（`ExchangeRateProvider`，没有汇率时报错）。按关联单号匹配出库单（服务商单号 / 出库单号 / 包裹号）或入库单，**入账**（`ecom_owh_fee_alloc` 记录去向）：出库单的**操作费、尾程运费**——包裹已发货的按订单本位币金额分摊加到订单物流成本（`shipping_cost`）并重算利润（利润报表的尾程运费）；还没发货的待入账，发货时作为包裹运费；**仓租、入库费**等按 SKU 的费用按费用当月从该仓库发出的销量分摊到 店铺 × 平台 SKU（当月没有销量时平均分到映射该物料的在线商品），利润报表作为仓储费（仓租）/ 入库配置费 / 其他费用扣除（`EcomProfitMapper.selectAllocations`、看板 `selectAllocationByDay` 合并了 `order_id` 为空的分摊行）；入库单的费用没有 SKU 时计入来源货件的店铺；都归属不了的为「无法归属」，补充在线商品映射后可「重新入账」。页面按类型汇总并可查看每条费用的入账明细 |

**定时任务**（只处理启用且开启自动同步的账号）：`ecom.owhOutbound`（每 15 分钟，自动推送 + 同步出库）、`ecom.owhStock`（每 2 小时）、`ecom.owhInbound`（每小时，入库单、退件单、调拨单）、`ecom.owhFee`（每天 3:30，最近 7 天）；任务中需要生成出入库单时以系统身份执行（`EcomOwhSupport.asSystem`）。服务商接口都在事务之外调用，批量推送 / 同步逐条处理，一条失败不影响其他。

**权限**：`ecom:owhAccount:list/add/edit/remove/mapping`、`ecom:owhStock:list/sync/adjust`、`ecom:owhInbound:list/add/push/sync/cancel`、`ecom:owhOutbound:list/push/sync/cancel`、`ecom:owhFee:list/sync`、`ecom:owhReturn:list/add/push/sync/cancel`、`ecom:owhTransfer:list/add/push/sync/receive/cancel`、`ecom:owhDiff:list/handle`（按钮 5200–5270）；电商运营全部，总经理只读。字典 320–329（系统字典）：`ecom_owh_provider`、`ecom_owh_inbound_status`、`ecom_owh_outbound_status`、`ecom_owh_fee_type`、`ecom_owh_inbound_source`、`ecom_owh_fee_status`、`ecom_owh_return_status`、`ecom_owh_transfer_status`、`ecom_owh_diff_status`、`ecom_owh_diff_source`。`ecom_owh_outbound`、`ecom_owh_fee_alloc` 带 `store_id`，自动受店铺数据权限约束。

**演示数据**：`owh/demo/OwhDemoContributor`（order 130）：谷仓美国（映射「美国海外仓（洛杉矶）」）、万邑通英国（新建「万邑通英国仓（伯明翰）」）两个测试环境账号（**关闭自动同步**，定时任务不会请求服务商，页面上不出现连接失败）与物流产品，万邑通账号 3 个物料使用自己的 SKU（`WN-` + 物料编码），英国仓设置了不良品仓与收货地址；国内仓发往海外仓的在途调拨与 TikTok 美国店的头程货件生成入库单（已收货并已转可用、收货中、已推送、草稿，其中英国仓一批少收 1 件，产生一条待处理的收货差异）；审单规则「美国 / 英国订单走海外仓」与 Shopify、eBay 店铺近两周的美国 / 英国订单，推送后分别为已发货（自动出库、回传）、已推送、截单中、已取消、推送失败和待推送；已发货出库单的尾程运费与操作费（计入订单物流成本）、未发货出库单的操作费（待入账）、近 4 个月各 SKU 的仓租；已发货订单的退货生成退件单（已收货含不良品：英国仓转入不良品仓、美国仓多件时报废出库，已推送，草稿）；海外仓调拨（美国到英国海外仓在途、英国海外仓到国内仓调出仓处理中、国内仓到英国海外仓已收货、草稿）；按 ERP 账面生成的库存快照（含锁定、在途，几个 SKU 有盘盈 / 盘亏，另有一个系统没有的退货 SKU）。演示中不调用服务商，推送 / 同步的结果经 `EcomOwhInboundService.applyRemote`、`EcomOwhOutboundService.applyState`、`EcomOwhReturnService.applyRemote`、`EcomOwhTransferService.recordPushed` / `applyOutState` 写入（服务商回调也可以用这些方法），之后的出库、回传、入账都走正常流程。

**测试**：`EcomOverseasWarehouseTests`（本地 HTTP 服务模拟谷仓、万邑通、4PX：万邑通 / 4PX 签名由模拟服务重新计算核对、谷仓请求头、授权只写不读与缺少授权的提示；库存同步、差异、盘盈 / 盘亏调整、服务商已没有的 SKU；货件生成入库单、修改装箱、推送报文、部分收货与收货完成后 ERP 签收（定时任务以系统身份执行）；审单规则指定海外仓的订单不能本地打单、推送失败与重推、同步拿到运单号后自动发货回传、已推送的包裹不能直接取消、直接取消与截单；费用去重、计入订单物流成本与利润、未发货的待入账在发货时作为运费、仓租分摊到店铺 SKU 并出现在利润报表的仓储费中；关闭自动同步的账号被库存、出库定时任务跳过而手工同步照常；SKU 映射在库存识别、出库报文、入库明细中的转换与唯一性；退件推送、质检结果同步后 ERP 退货入库与不良品转入不良品仓；海外仓之间调拨的 B2B 出库报文、出库后在途、调入入库单收货后已收货，海外仓到本地仓确认收货，本地仓到海外仓直接在途，取消；入库单少收后按实收入库、差异出库、头程货件记实收、差异处理（确认损耗需原因、找回补收、不能重复处理）；退件少收时退货单按实收生成销售退货；调入本地仓按实收确认收货与调出方损耗；已推送入库单 / 退件单的接口取消、标记已作废、重新生成，已开始收货的不能取消；推送响应丢失后重推与取消都不会重复发货）；`OwhConnectorsTest`（lemon-ecom 单元测试）核对三家服务商的报文字段与状态映射。

说明：组合商品按组件物料出库 / 退件（海外仓按物料 SKU 管理库存）；入库单 / 调拨单的「按实收」在 ERP 中表现为「在途调拨整单收货 + 同时差异出入库」，在途存货金额与凭证保持一致。

### 报关资料与货代询价

代码在 `modules/ecom/customs`（报关）和 `modules/ecom/freight`（询价），各自有 `*MapperConfig` 登记 Mapper；前端 `views/ecom/customs-info`、`customs-doc`、`customs-refund`、`freight-rfq` 和免登录页 `views/freight-quote`；语言包 `ecomCustoms.js`、`ecomRfq.js`。单据编号：报关单据 `BGD`（`EcomCustomsDocNos`）、头程询价单 `XJ`（`EcomFreightDocNos`）。

| 功能 | 说明 |
| --- | --- |
| 物料报关信息 | `ecom_material_customs`（每个物料一条，不改物料表）+ `ecom_material_customs_dest`（目的国 HS 编码与关税率）。申报单价按**报关单位**，`unit_ratio` 为 1 物料单位等于多少报关单位；净重、毛重按物料单位。可以只保存一部分，生成单据时再检查。Excel 导入按物料编码新增或更新，空单元格保留原值，目的国编码写成一列 `US:8504409550:25;DE:85044090:3.7`；列表导出的列与导入模板相同。有报关信息的物料不能删除 |
| 报关单据 | `ecom_customs_doc` 及 `_inbound`（货件）、`_item`（商品行）、`_detail`（物料明细）、`_box`（装箱明细）。由一个或多个头程货件生成，计算在 `CustomsDocBuilder`（纯计算）：按 HS 编码 + 中文品名合并（报关单位、原产国不同时不能相加，分开列）；净重 = 数量 × 单件净重；毛重取各箱毛重，混装箱按箱内物料的重量占比分摊，箱数计入占比最大的一行；没有装完箱或有箱没填毛重时取货件表头并给出提示；申报币种不同的按当月记账汇率折算。`POST /ecom/customs-doc/preview` 返回缺少资料的物料和字段，缺少时不能生成。**保存的是快照**，之后修改资料、货件不影响，草稿可「重新取数」。一个货件只能在一张未取消的单据中。状态 `CustomsStatus`：草稿 → 已申报 → 已放行，已申报可退回草稿，草稿、已申报可取消 |
| 打印与导出 | 报关草单 `ecom.customsDeclaration`、商业发票 `ecom.commercialInvoice`、出口装箱单 `ecom.exportPackingList`、申报要素表 `ecom.declareElements`，都由 `customs-doc/customsPrint.js` 从同一份快照组装；导出 Excel 为一个文件、每种单据一个工作表（`utils/excel.js` 的 `writeWorkbook`） |
| 出口退税测算 | `GET /ecom/customs-doc/refund`：按申报日期统计已申报、已放行的单据，可退税额 = 数量 × 不含税采购单价 × 退税率（快照）。采购单价取申报日期前（最早到统计起始日前一年）已勾稽增值税专用发票的采购入库均价（`RefundBasis.INVOICE`），没有时用物料参考成本并标注（`REF_COST`）；缺成本或退税率的物料不计入。只供参考，不做申报 |
| 货代询价 | `ecom_freight_rfq`（询价单）、`ecom_freight_rfq_supplier`（物流商与报价链接）、`ecom_freight_quote`（报价）。由头程货件 / 发货计划带出或手工填写，货物性质按物料的带电、带磁自动带出。状态 `FreightRfqStatus`：草稿 → 询价中（生成链接，货物信息不能再改，可以追加物流商、调整截止时间）→ 已选定；未选定前可取消 |
| 比价与写回 | `EcomFreightQuoteService`：计费重按 `FreightChargeMode`（毛重；体积重与毛重取大；整票），总价 = 单价 × 计费重 + 附加费，按当月汇率折算本位币；没有汇率的报价排在最后、不能选定。选定时固定计费重、汇率、总价。写回调用 `EcomInboundService.applyFreight`：更新运费、承运商、物流渠道（不选时按供应商 + 渠道名匹配），草稿直接更新，已发运的按补录费用重新分摊单件头程成本；一张询价单只写回一个货件，写回后不能撤销选定 |

**免登录报价接口** `/ecom/public/freight-quote`（GET 查看、PUT 提交，`SecurityConfig` 放行），改动时注意：

- 令牌为 `SecureRandom` 32 字节，明文只在生成时返回一次，库中只存 SHA-256；页面地址为 `/freight-quote#令牌`，放在 `#` 之后、请求时走 `X-Quote-Token` 请求头，不进访问日志、Referer 和操作日志。链接在截止时间后 3 天失效，可撤销、重新生成（原链接失效）。
- 格式不对、不存在、过期、撤销、租户停用一律返回 `ecom.error.freight.linkInvalid`。按哈希跨租户查找（只取租户与 ID）后，用 `TenantContext.callAs` 进入所属租户，再由 `EcomStoreScope.unrestricted` 排除访问者自己登录状态的影响。
- 返回 `FreightViews.PublicRfq`：不含店铺、来源单据、内部备注、其他物流商和选定结果；内部代录的报价也不显示给物流商。新增字段时先确认可以对外。
- `FreightPublicGuard`：每个 IP 每分钟 120 次请求、20 次提交（按实例计数），请求体不超过 64 KB；每个物流商最多 10 个渠道报价。保存时锁定询价单，与选定、取消互斥。

数据权限：询价单按来源单据的店铺过滤，手工询价（没有店铺）都可见；报关单据可以跨店铺，包含不可见店铺的货件时整张不可见（`ecom_customs_doc_inbound.owner_store_id`）。

权限：`ecom:customsInfo:list/add/edit/remove/import`、`ecom:customsDoc:list/add/edit/remove/declare`（申报、放行、退回、取消）、`ecom:customsRefund:list`、`ecom:freightRfq:list/add/edit/remove/invite/quote/award/apply`。测试 `EcomCustomsTests`、`EcomFreightRfqTests`。

### 演示数据

用户打开系统就能看到一个跨境卖家的完整业务数据。代码在 `modules/ecom/demo`：

| 部分 | 说明 |
| --- | --- |
| 框架 | `DemoContributor`（组成部分，`order` 从小到大执行，`key` 用于日志与进度）、`DemoContext`（固定种子的随机数、基准日 `today`、历史天数 `days` = 120、组成部分之间的共享值，键见 `DemoKeys`：店铺、物料、在线商品、本地仓 / 平台仓 / 不良品仓、物流渠道、供应商、运营用户、订单 ID）。`DemoDataService` 收集全部 `DemoContributor` Bean，每个在自己的事务（`TransactionTemplate`）中执行，失败记录日志和进度、继续后面的部分；当前租户已有 `DEMO-` 开头的店铺或正在生成时拒绝（`ecom.error.demo.generated` / `running`）；进度按租户保存在内存中（单实例）。逐条处理、一条失败不影响其他的作业（审核、打单发货、退货、结算导入与确认、回款）用 `DemoTx` 在独立的新事务中执行 |
| 触发 | `POST /ecom/demo/generate`（`ecom:demo:generate`，菜单按钮 5700，超级管理员、电商运营，`@OperLog`；`DemoDataJob.generateAsync` 以发起人身份异步执行，`@Async` 传递租户，异步线程中设置登录用户和默认语言）、`GET /ecom/demo/status`（`ecom:dashboard:list`）。电商看板本月和今天都没有订单时显示「生成演示数据」入口（`components/ecom/DemoDataBanner.vue`：确认 → 后台生成 → 显示进度 → 完成后刷新看板，语言包 `ecomDemo.js`）。配置 `lemon.ecom.demo-data.auto-generate`（环境变量 `LEMON_ECOM_DEMO_DATA`，默认 false）为 true 时，应用启动完成后在后台线程中以平台租户（单租户模式即当前库）管理员的身份生成一次，已有则跳过；`lemon-admin/build.gradle` 给 `bootTestRun` 设置了该系统属性（本地体验自动生成），`test` 任务不设置；docker 的 `.env.example` / `docker-compose.yml` 有同名变量 |
| 基础组成部分（order 0–99） | `setup`(0)：近 6 个月的币种汇率（已有的不改）、品牌与站点字典（`DictLookup.ensureBusinessValue`）、仓库（深圳国内发货仓、亚马逊 FBA 美 / 德 / 日仓、美国海外仓、不良品仓）、头程货代与物流渠道（头程空派 / 海派，尾程云途 / 4PX / DHL / 虾皮 SLS，含费率）、启用德 / 日 / 新 / 美的内置税率；`users`(5)：3 个电商运营演示账号和 1 个会计账号 `demo_finance`（`UserAccountProvisioner.create(…, roleCodes)`，初始密码为系统参数「初始密码」，超出租户账号上限时不建、店铺负责人改为当前用户）；`catalog`(10)：两级物料分类、4 个品牌、40 个商品（规格、重量尺寸写在备注、参考成本、零售价、条码、安全库存），每个商品用 Java2D 画一张示意图（`DemoImages`：渐变底 + 品类图标 + 英文首字母 + 品牌）走物料图片上传，6 家供应商与供货价；`stores`(20)：10 个店铺（编码 `DEMO-`，见 `DemoCatalog.STORES`），授权状态有已授权 / 需重新授权（写一条失败的授权日志）/ 未授权，授权信息是明显的占位值，接口地址指向本机不可用端口 `http://127.0.0.1:9`、沙箱、关闭自动同步订单与库存回传，定时任务不会访问真实平台；`listings`(25)：各店铺在线商品（FBA / 海外仓 SKU、自发货 SKU、多件装、3 个组合商品、同款不同色共用父商品），少量下架 / 信息不完整，以及 8 个未配对 SKU（SKU 配对中心与异常订单演示）；`plan`(30)：在内存中生成订单计划（`DemoOrderPlan`：增长趋势、周末效应、会员日等大促峰值，FBA / 自发货 / 海外仓混合，多币种，今天截止到当前时刻）并按库存周期统计各仓需求；`purchase`(35)：按需求给国内仓备货（每家供应商三批已入库的采购订单，一张部分到货、一张在途）；`inbound`(40)：每个平台仓三批已签收的头程货件（签收日为各周期开始，费用分摊为单件头程成本）和两批在途货件，发货计划（草稿、已确认、已生成货件）；`orders`(50)：见下行；`order-ops`(55)：近三天的自发货订单经真实流程审核（生成包裹 / 缺货）、填写运单号、包裹发货（逐单出库、回传）、挂起；`returns`(60)：约 3% 的已发货订单退货退款（退回原仓 / 不良品仓、仅退款、各种进度）；`settlements`(65)：亚马逊三站双周结算、TikTok 双周、虾皮马来月结（经结算报告导入：订单收入、佣金、FBA 配送费、退款、退货处理费，与不挂订单的仓储费、订阅费等），除最近一期外已确认并生成收款单，较早的登记了回款到账；`planning`(70)：每日库存快照（按出入库单的业务日期回推 120 天，只读查询 `EcomDemoMapper`）、平台库存报告（少量差异）、补货设置、销量预测（含一个大促事件）、采购计划（草稿 / 已审核 / 已下单）、自定义费用映射；`ads`(80)：亚马逊 SP 广告活动 / 广告组 / 投放、120 天活动与投放报告、活动 × SKU 日报（三层一致）、搜索词、规则与执行日志、分时策略；`cs`(90)：买家消息会话（虾皮、TikTok）、评价与 Feedback、请求评价记录、回复模板、售后工单（关联退货单与补发订单） |
| 财务凭证 | `finance`(95)：租户还没有科目期初时录入期初（银行存款 / 实收资本 300 万），账期已到的采购应付按供应商付款，每月日常费用（房租、工资、水电、办公费，费用支出单确认时生成凭证），再用财务模块「按单据生成凭证」（`FinBillService.generateVouchers` / `FinSettlementService.generateVouchers`，取数 `unvoucheredIds`）给演示期间的应收应付（采购入库、销售出库 / 退货、运费等）和收付款（含供应商付款、平台结算收款）生成凭证，科目按凭证科目设置（演示商品分类放在内置「成品」下，存货为库存商品）。`finance-close`(9900，在所有组成部分之后)：给其他组成部分后来写入的单据补生成凭证，逐月成本核算生成成本结转凭证（核算后的期间不能再办理出入库，所以放在最后），再以会计演示账号 `demo_finance`（制单人不能审核自己的凭证）把演示期间未审核的凭证审核并记账，不结账。总账、科目余额表、明细账、资产负债表（平衡）、利润表、现金流量表、经营分析都有数据；平台费用按结算周期结束日确认为销售费用；`finance-close` 另按月生成跨境物流费（头程货件费用 + 自发货尾程运费）和平台广告费的费用支出单（销售费用），最近一个月利润率约 20% |
| 订单写入 | 三天前的历史订单走批量写入路径（与 `EcomOrderService.saveDraft` 同样的字段与口径：汇率、佣金估算、税率、在线商品匹配与组合展开、利润，只是不逐单查重、不执行审单规则），已发货的按「店铺 × 仓库 × 发货日」（28 天前按周）汇总生成销售出库（直接开单，同一物料合并一行、单价为加权平均），出库成本按物料成本单价分摊回订单行和组合组件；平台仓订单的物流成本按头程单件成本、亚马逊 FBA 配送费按件数与重量估算，自发货订单的物流成本按渠道费率试算，利润用 `EcomOrderService.computeProfit`。历史订单之后建立审单规则（大额人工审核、东南亚走 SLS、高货值走 DHL、美国走云途、其他走 4PX，带截单时间），再经 `saveDraft` 写入近期订单（规则生效）。库存按订单计划备货，任何日期的结存都不为负；缺货演示物料（智能喂食器）只备历史需求，近期订单审核时缺货 |
| 其他开发线 | 各功能的组成部分用 100 及以上的 order，需要的基础数据从 `DemoContext`（`DemoKeys`）读取或按店铺编码 `DEMO-` 查询，不再自己造店铺 / 物料 |

测试 `EcomDemoDataTests`：在新建的租户中（单租户模式下在当前库）经接口异步生成，检查基础组成部分都没有失败，店铺、带图商品、在线商品、订单数量与各作业环节，今天有订单，库存不为负，已发货订单都有出库单，汇总出库单的数量与订单一致，看板、趋势、利润报表（订单与结算口径）、包裹、广告、客服、补货、销量统计、商品分析、预测接口都有数据，汇总出库单的应收单都已生成凭证、凭证已记账、成本已核算，上月资产负债表平衡、利润表有收入成本费用且没有成本未结转的提示，重复生成被拒绝，耗时在 6 分钟以内（本机约 1 分钟）。

### 产品开发与 1688 采购

对照领星 / 积加的产品开发与 1688 采购：候选产品从调研、打样、审批到生成物料的全过程，利润试算器，1688 开放平台下单与订单跟踪。代码在 `modules/ecom/dev`（子包 `ali1688`、`controller`、`dto`、`entity`、`mapper`、`model`、`service`、`demo`，Mapper 由 `DevMapperConfig` 单独扫描，XML 在 `mapper/ecom/dev/`），前端 `views/ecom/dev-project`、`dev-board`、`profit-calc`、`ali1688-account`、`ali1688-offer`、`ali1688-order`，公共组件 `components/ecom/dev`（`ProfitCalculator`、`ProfitResultView`、`ProfitCompare`、`SchemeTable`、`Ali1688OrderModal`、`Ali1688PoPanel`），接口 `api/ecom/dev.js`，语言包 `locales/<语言>/ecomDev.js`。菜单：电商下新分组「产品开发」（980：开发项目 550、开发看板 551、利润试算 552），「库存与物流」下的 1688 账号 553、1688 货源 554、1688 采购单 555（按钮 5500–5552）。

| 功能 | 说明 |
| --- | --- |
| 开发项目 `/ecom/dev-project` | `ecom_dev_project`，编号规则 `KF`（`EcomDevDocNos`），数据权限按创建人部门 + 创建人。资料：产品名称、品类（物料分类）、品牌、来源（业务字典 `ecom_dev_source`：1688 选品、平台热卖、展会 / 工厂、自主设计）、目标平台 / 站点（站点币种自动带出）、竞品链接 / 售价 / 评论数 / 评分、预估月销、目标售价（站点币种）、预估采购价（本位币）、包装尺寸重量、开发负责人（默认创建人）、卖点、调研说明；图片最多 10 张（`ecom-dev/` 目录，详情中上传、删除、设主图），附件（业务记录类型 `ecom_dev_project`，`DevRecordTypes`）。状态 `DevProjectStatus`（字典 `ecom_dev_status`）：待调研 → 调研中 → 打样中 → 待审批 → 已通过 / 已驳回，进行中可放弃（原因必填）。**手工流转**（`POST /{id}/move`）只能按 `DevProjectStatus.MOVES` 在待调研、调研中、打样中、已驳回、已放弃之间移动；新增样品时待调研 / 调研中的项目自动进入打样中。只有待调研、调研中、打样中、已驳回可以修改；只能删除没有生成物料的待调研、已驳回、已放弃项目（样品、流转记录一并删除，试算方案取消关联）。每次操作写 `ecom_dev_log`（创建、流转、提交、撤回、通过、驳回、放弃、生成物料，含说明与操作人） |
| 样品记录 | `ecom_dev_sample`：供应商（档案，或未建档的工厂 / 1688 店铺名称）、样品链接、数量、样品费（含运费）、大货报价、申请 / 到样日期、评估结论（字典 `ecom_dev_sample_result`：待评估 / 合格 / 不合格）、评估意见；列表显示样品数、合格数、样品费合计 |
| 审批 | 提交审批（`POST /{id}/submit`）要求填写预估采购价和目标售价（建议先保存试算方案回写试算利润率）。流程「开发项目审批」（`ecom_dev_project`，`EcomDevFlowBusinesses` 声明变量：`estMargin` 试算利润率、`estProfit`、`targetPrice`、`estPurchasePrice`、`estMonthlySales`、`sampleFee` 样品费合计、`platform`、`projectName`；`init.sql` 内置未发布的模型：部门主管 → 利润率 < 20% 时总经理）已发布时发起流程（状态显示待审批 + 审批流程中），通过后为已通过并**自动生成物料**，驳回为已驳回，撤销 / 终止恢复提交前的状态；未发布时进入待审批，由有 `ecom:devProject:approve` 权限的人在项目中通过（填写意见）或驳回（原因必填）。待审批可撤回（流程仍在运行时撤销）。首页待办「待审批的开发项目」（只统计手工审批的） |
| 生成物料 | 审批通过时按项目的名称、品类、品牌、参考成本 = 预估采购价新建物料（编码按物料编码规则，单位默认「个」），图片复制为物料图片（`WmsMaterialImageService.copyFromUrls`）；物料被删除后可在项目中重新生成（可指定编码、单位、规格）。详情中「创建刊登草稿」直接打开刊登中心的新建刊登（`views/ecom/publish/CreateDraftModal`，带出物料与标题，保存后进入刊登中心），「新建在线商品」跳到在线商品并打开新增表单带出该物料（`/ecom/listing?newMaterialId=`） |
| 开发看板 `/ecom/dev-board` | `GET /ecom/dev/project/board`：每个状态一列（项目数 + 最近更新的 200 张卡片），卡片显示图片、平台站点、目标售价、试算利润率（≥15% 绿、<15% 橙、负数红）、样品合格 / 全部、负责人。拖拽改状态：可手工流转的状态之间移动（放弃要填原因），拖到「待审批」为提交审批，从「待审批」拖到「已通过 / 已驳回」为手工审批（没有发起流程时）；不允许的列在拖动时变灰 |
| 利润试算 `/ecom/profit-calc` | `EcomProfitCalcService` 解析参数后由纯计算的 `ProfitCalculator` 计算（详情中的「利润试算」页签复用同一组件 `ProfitCalculator.vue`，参数变化自动重算）。收入 = 售价 × 汇率；税费：VAT / GST 为价内税 = 售价 − 售价 ÷ (1 + 税率)，销售税由平台代收不计；佣金 = max(售价 × 佣金率, 最低佣金) + 每单固定费；广告 = 售价 × 广告占比；退货损失 = 售价 × 退货率；配送费 / 尾程运费手填，亚马逊可勾选「FBA 自动估算」——按「FBA 费用核查」中维护的站点尺寸分段与费率（`FbaRateService.quote`），该站点没有维护时美国站用内置估算 `FbaFeeEstimator`（按尺寸分段：小号标准 / 大号标准 / 大件 / 超大件，发货重量取实重与体积重 ÷ 139 的较大者，售价低于 10 美元按低价 FBA 减免）；头程：按物流渠道费率（`EcomLogisticsService.estimate`，目的国 = 站点国家，UK → GB）、每公斤单价或每立方米单价，计费重 = 海运按实重、其他按 max(实重, 长 × 宽 × 高 ÷ 6000)，或手填单件头程；关税 = 采购价 × 关税率。利润 = 收入 − 站点费用 × 汇率 − (采购价 + 头程 + 关税 + 其他成本)，利润率 = 利润 ÷ 收入，ROI = 利润 ÷ 落地成本；**保本价**、**目标利润率的建议售价**对售价二分求解（配送费随售价变化时也成立，向上取到分），无法达到时提示。没有填写的佣金率 / 最低佣金 / 固定费按「佣金费率」匹配，币种按佣金费率 → 站点（`DevMarketplaces`），汇率取当月汇率（`ExchangeRateProvider`，没有时报错 `ecom.error.dev.exchangeRateMissing`），税率按佣金费率上的默认 VAT → 「税务」中站点国家的启用税率 → 不计税（`GET /defaults` 供页面显示为占位值）。结果含本位币与站点币种的成本明细、占收入比例、计费重、FBA 分段与提示。**多平台对比**（`POST /compare`，最多 12 个）：同一产品在多个平台 / 站点按各自的佣金、币种、汇率、税率试算，售价留空时按目标利润率反算，某个平台失败（如没有汇率）只在该行提示。**试算方案** `ecom_profit_scheme`：保存时服务端重新试算并保存参数 JSON 与结果摘要（列表不返回参数），可载入；在开发项目中保存的方案回写项目的试算利润与利润率 |
| 佣金费率 | `ecom_commission_rate`：平台 × 站点（空为全部站点）× 类目（空为默认）唯一，佣金率、单件最低佣金、每单固定费（站点币种）、币种、默认 VAT；匹配顺序 站点 + 类目 → 站点 → 全部站点 + 类目 → 全部站点。内置常见平台的默认值（亚马逊美 / 加 / 墨 / 英 / 德 / 法 / 意 / 西 / 日 / 澳、eBay、沃尔玛、TikTok、Shopee、Lazada、速卖通、Shopify、美客多、Ozon、野莓、Temu），新租户由 `DevTenantInitializer` 复制，可修改 |
| 1688 账号 `/ecom/ali1688-account` | `ecom_1688_account`：AppKey、AppSecret 与令牌由 `CredentialCipher`（AES-256-GCM，与店铺授权同一密钥）加密保存、不返回前端（只返回 `secretSet` / `authorized`），默认收货地址（一键下单使用），默认账号，自定义网关地址（联调用）。**OAuth**：`POST /{id}/authorize-url` 生成 `https://auth.1688.com/oauth/authorize?client_id&site=1688&redirect_uri&state` 授权页，回调 `GET /api/ecom/oauth/callback/alibaba1688`（与店铺回调同一放行前缀，`Ali1688OAuthController`，state 带租户、账号、过期时间并签名，前缀 `A1688` 与店铺 state 区分）用授权码换取令牌（`system.oauth2/getToken`，`need_refresh_token=true`），保存 memberId、登录名、令牌与过期时间；调用接口前访问令牌 10 分钟内过期时用刷新令牌自动刷新，也可手动刷新 / 清除授权；最近一次失败原因显示在账号上。有采购单的账号不能删除 |
| 1688 货源 `/ecom/ali1688-offer` | `ecom_1688_offer`（一个物料一个货源）：粘贴 1688 链接（`detail.1688.com/offer/{offerId}.html`、`m.1688.com/offer/…`、`offerId=`，链接中带 specId / skuId 时一并识别）或商品 ID，有已授权账号时调用商品详情（`alibaba.cross.productInfo`）选择规格，保存标题、主图、规格属性、单位、价格（规格价，没有规格时取起批价）、阶梯价、起批量、库存、卖家登录名与名称；没有账号时手工填写。对应供应商（采购订单的供应商）、数量换算（1 个 1688 单位 = 多少物料单位）、价格提醒阈值（%）。**同步价格库存**（手动或定时任务 `ecom.ali1688PriceSync`，每天 7 点，最久未同步的优先，最多 500 个）：价格变动写 `ecom_1688_price_log`（原价、新价、幅度），幅度不小于阈值（未设置时任何变动）标记待确认并进首页待办，确认后清除；同步失败（如下架）记在货源上 |
| 一键下单与 1688 采购单 `/ecom/ali1688-order` | 采购订单详情的「1688 采购」页签（`Ali1688PoPanel`）或 1688 采购单页面「从采购订单下单」：预览（`GET /preview/{poId}`）把已审核 / 部分入库的采购订单中未入库的明细按物料货源换算下单数量（未入库数量 ÷ 换算，向上取整，低于起批量时提示），按卖家拆单；没有货源、已全部入库、已下过单（未取消）的明细列出不下单。下单（`POST /ecom/1688/order`）逐个卖家调用 `alibaba.trade.fastCreateOrder`（flow=general、账号收货地址、cargoParamList、买家留言、同一商品规格的多行合并数量；outOrderId = 采购订单号-商品内容摘要-第几次下单，没有收到响应而重试时不变，1688 据此幂等；不在事务中），成功的保存为 `ecom_1688_order` / `_item`（实付、运费，状态待付款），失败的卖家、部分没有下单成功的商品列出原因（账号上记录），可以再次下单；采购订单的外部单号回写为 `1688:第一个订单号`（多张时加 `+张数`，已被其他来源占用时不覆盖，取消后重新计算）。**同步**（手动 / 批量 / 定时任务 `ecom.ali1688OrderSync` 每小时同步未结束的订单）：`alibaba.trade.get.buyerView` 取状态（`Ali1688OrderStatus`，字典 `ecom_1688_order_status`：待付款 / 待发货 / 待收货 / 已收货 / 交易成功 / 已取消 / 交易终止，保留原始状态）、实付（含运费）、货款、运费、下单 / 付款 / 发货 / 收货时间、物流公司与单号，有运单时取物流轨迹（`getLogisticsTraceInfo.buyerView`，查不到轨迹不影响状态和运单号）；待付款的可合并获取支付链接（`alibaba.alipay.url.get`，同一账号）打开 1688 收银台，或取消（`alibaba.trade.cancel`）。采购订单页签中显示本订单的 1688 采购单与实付合计，首页待办「待付款的 1688 采购单」 |
| 签名 | `Ali1688Signer`：签名因子 `param2/1/{namespace}/{name}/{appKey}` + 除 `_aop_signature` 外全部参数（含 `access_token`、`_aop_timestamp`）各自拼成 key + value 后按字典序排序拼接，以 AppSecret 做 HMAC-SHA1，转大写十六进制 |

**权限**：`ecom:devProject:list/add/edit/remove/approve/material`、`ecom:profitCalc:list/save/rate`（开发项目详情中的试算按 `ecom:devProject:list` / `edit` 也可使用）、`ecom:ali1688Account:list/edit`、`ecom:ali1688Offer:list/edit/sync`、`ecom:ali1688Order:list/create/sync/cancel`；电商运营全部（审批除外），采购员利润试算与 1688 采购全部，总经理查看全部并可审批开发项目，普通用户只读。字典 350–353：`ecom_dev_status`、`ecom_dev_sample_result`、`ecom_1688_order_status`（系统字典）、`ecom_dev_source`（业务字典）。引用检查 `DevReferenceChecker`：物料被货源 / 1688 采购单引用、供应商被样品 / 货源引用、用户是开发负责人时不能删除；合并供应商时样品与货源改指向保留的供应商（开发项目生成的物料被删除不阻止，可重新生成）。

**需要用真实 1688 账号核对**（见 `Ali1688Client` 类注释）：应用需申请采购解决方案与交易、物流相关 API 权限，`alibaba.cross.productInfo` 要求先建立跨境铺货关系；同一个 `outOrderId` 重复下单时返回原订单还是报错；`addressParam` 需要 1688 能识别的省市区文本（或 districtCode），单规格商品不传 specId；令牌有效期；业务错误的返回形式（HTTP 400 / 401 的 `error_code` 或 200 且 `success=false`）。FBA 内置估算为 2024 年美国站标准费率，以「FBA 费用核查」中维护的费率为准。

**演示数据**：`dev/demo/DevDemoContributor`（order 160）：16 个开发项目覆盖全部状态（亚马逊美 / 英 / 德 / 日站、TikTok、沃尔玛、eBay、Temu），每个带 Java2D 示意图，打样中及之后的有两条样品记录（不合格 / 合格或待评估），有售价的保存试算方案并回写试算利润率，已通过的经审批生成了物料，驳回 / 放弃带原因，流转记录分布在最近两个月；同一款充电宝在美 / 德 / 日站、沃尔玛、TikTok 的独立试算方案；一个填好收货地址、未授权的 1688 账号（不会调用真实接口）；约 34 个演示商品关联 1688 货源（价格、起批量、库存、三档阶梯价，三分之一有历史调价，部分待确认）；从演示采购订单生成的 1688 采购单（交易成功含完整物流轨迹、已收货、待收货、待发货、待付款，以及一张取消后重新下单的记录），并回写采购订单外部单号。

**测试**：`EcomProductDevTests`：开发项目流转规则、样品自动进入打样中、方案回写试算利润率、提交 / 撤回 / 驳回 / 重新提交 / 手工通过生成物料（名称、参考成本）、流转记录、看板、删除限制；发布流程后提交、流程中不能手工审批、流程通过生成物料、流程驳回、撤回撤销流程；利润试算正算（收入、成本明细、利润、利润率、ROI、保本价）、反算建议售价、无法达到的利润率、最低佣金、VAT 价内税与销售税、FBA 分段估算、物流渠道头程与计费重、每公斤 / 每立方米头程、佣金费率维护与默认参数匹配、多平台对比；1688 签名与链接解析；本地 HttpServer 模拟 1688（校验每个业务请求的签名与令牌）：OAuth 授权回调、关联货源取规格价格、价格变动提醒与确认、一键下单（报文、拆单、回写外部单号、防重复下单）、同步状态 / 实付 / 物流轨迹、支付链接、取消后清除外部单号并可重新下单、删除限制。

### AI 运营助手

代码在 `modules/ecom/assistant`（Mapper 单独登记 `AssistantMapperConfig`，XML 在 `mapper/ecom/assistant`），前端 `views/ecom/ops-report`、`views/ecom/banned-word`、`components/ecom/assistant`（`CompliancePanel`、`HighlightText`、`ListingAiButton` / `ListingAiModal`、`useListingCompliance`、`bannedWords.js`），接口 `api/ecom/assistant.js`，语言包 `ecomAsst.js`，后端消息键 `ecom.*.asst.*`。菜单在「运营管理」下的「智能运营」分组（985，页面 580 运营日报、581 违禁词库；按钮 5800–5802、5810–5812，刊登中心的「AI 写 Listing」5820 `ecom:publish:ai`），授予超级管理员、电商运营，总经理只读。

| 功能 | 说明 |
| --- | --- |
| 电商问数工具 `assistant/tool` | 实现 `AiTool`，执行期间店铺数据权限生效：`ecom_sales_compare`（本期与对比期 / 环比按店铺、平台、站点、SKU 汇总，复用 `EcomReportService.byStore / bySku`；SKU 维度给出 `profitChangeBreakdown`——销售额、平台费用、退款、商品成本、物流、广告各自对利润的影响，以及售价、单位成本、退货件数、差评数，用来回答「哪些 SKU 利润下滑、原因是什么」）、`ecom_ads_insight`（店铺概览含 ACOS / TACOS 与环比、活动排行、SKU、零转化搜索词、出单搜索词，复用 `EcomAdAnalysisService`）、`ecom_returns_reviews`（退货原因与按 SKU 明细、差评内容、评分汇总）、`ecom_order_issues`（异常 / 超时未发货 / 即将到期，`hoursLeft`）、`ecom_fba_insight`（库龄、冗余、可售天数不足、待提交索赔）。公共参数在 `AssistantToolSupport`：`store`（名称 / 编码）、`platform`、`marketplace` 在可见店铺中匹配，没有匹配时报错并列出可选店铺。AI 问数页面在有 `ecom:report:list` 权限时显示电商推荐问题 |
| 运营日报 `/ecom/ops-report` | `EcomOpsReportBuilder` 由程序汇总一天的数据（不依赖 AI）：核心指标（对比前一天、前 7 天日均）、店铺表现、异常 SKU（销量骤降、利润下滑、退货率升高）、新差评、断货风险（补货建议紧急 / 预警且日均 ≥ 0.5）、广告异常（超预算、ACOS 偏高、花费无转化）、待办（`OpsTodoKind`）与要点（只存代码与参数，详情按当前语言生成）。`EcomOpsReportService` 保存为 `ecom_ops_report`（JSON 内容 + 列表字段），同日同店铺范围（`scope_key`：全部店铺为 `ALL`，否则为店铺 ID 的 MD5）覆盖；AI 可用时经 `AiTextGenerator` 生成「要点与建议」（`NONE` 记录原因、`FAILED` 不影响日报）。可见性：`ecom_ops_report_store` 一店一行，被店铺数据权限自动过滤，`store_count` 与可见行数相等才显示 |
| 定时与订阅 | 任务 `ecom.opsReport`（`EcomOpsReportJob`，默认 `0 30 8 * * *`，参数 `daysAgo=1`）：生成全部店铺的日报，再按订阅（`ecom_ops_report_sub`，每人一条；店铺为空为订阅人可见的全部店铺，与订阅人的店铺权限取交集，用户角色经 `LoginUserLoader` 判断）分组生成并推送摘要 + 详情链接，同一日报对同一订阅人去重。渠道：站内消息与「第三方集成」中已开启消息推送的钉钉 / 企业微信 / 飞书——framework 新增 `message/ChannelMessageSender`、`ImChannel`，系统模块 `SysChannelMessageSender` 实现（`SysMessageService.write` 只写站内消息、不触发全局推送，提交后异步只推送到指定平台） |
| 违禁词库 `/ecom/banned-word` | `ecom_banned_word`：词、类型（业务字典 `ecom_banned_word_type`：禁用词、侵权品牌词、夸大宣传词、医疗功效词）、处理方式 `BannedWordLevel`（阻止发布 / 只提醒）、匹配方式 `BannedWordMatch`（整词 / 包含）、平台 / 站点（为空全部适用）、替换建议；内置约 60 个常见词（`builtin`，新租户由 `EcomBannedWordTenantInitializer` 复制）。匹配规则后端 `BannedWordMatcher`、前端 `bannedWords.js` 各一份需同步。刊登编辑页实时检查、高亮字段，「保存并发布」时阻止类拦下、提醒类二次确认；后端 `EcomPublishService.validate` 调用 `EcomBannedWordService.blockReason` 兜底 |
| AI 写 Listing | 刊登编辑页「AI 生成 / 优化」：`EcomListingAiService` 按平台标题长度、站点语言（`MARKETPLACE_LANGUAGES`）、勾选的关键词与适用的违禁词生成标题 / 五点 / 描述（JSON），结果再做合规检查后由用户确认填入；关键词为投放了同物料（或同款式）的广告组在搜索词报告中出过单的词（同站点、按订单数），没有时自动扩大到同品类 |

表结构见 `init.sql` 末尾「第五轮：AI 运营助手」段；字典 380–387（`ecom_ops_report_source`、`ecom_ops_report_ai_status`、`ecom_ops_push_channel`、`ecom_banned_word_type`（业务字典）、`ecom_banned_word_level`、`ecom_banned_word_match`、`ecom_ops_abnormal_type`、`ecom_ops_ad_alert_type`）。

- 演示数据（`assistant/demo`）：`AssistantReportDemoContributor`（order 180）生成最近 7 天「全部店铺」与「亚马逊三站」的日报，要点与建议为按当天数据拼出的示例文本（`ai_sample = 1`，页面标「示例」），以及当前用户、两个运营账号的订阅；`AssistantWordDemoContributor`（order 181）补充按平台 / 站点的自定义词和一条停用的词。
- 测试：`EcomAiAssistantTests`（问数工具的结果与店铺数据权限、无权限时不提供；日报无 AI / 模拟模型 / 模型失败、同日覆盖、列表可见性；定时推送站内消息与钉钉应用消息（本地桩）、未接入渠道不能选、不重复推送；违禁词匹配、范围、批量去重、合规检查与发布拦截；AI 写 Listing 的关键词与合规检查）。

### 自动化规则中心

「当…就…」自动化引擎（跨境 RPA），代码在 `modules/ecom/automation`（Mapper 单独登记 `AutomationMapperConfig`，XML 在 `mapper/ecom/automation`），前端 `views/ecom/automation`（规则列表、`RuleEditor` 三段式编辑子页、`ConditionGroup`、`ActionEditor`、`TemplateLibrary`、`TestRunPanel`）、`views/ecom/automation-log`、`views/ecom/automation-todo`，接口 `api/ecom/automation.js`，语言包 `ecomAuto.js`，后端消息键 `ecom.*.auto.*`。菜单在运营管理 → 智能运营（分组 985）：自动化规则 590、执行日志 591、待办提醒 592（按钮 5900–5903、5910，权限 `ecom:automation:*`、`ecom:automationLog:*`、`ecom:automationTodo:list`）。

| 部分 | 说明 |
| --- | --- |
| 触发器 `AutoTrigger` + `trigger/*TriggerSource` | 19 个：新订单、订单异常、订单预估亏损（`OrderSavedEvent` 提交后读订单，此时审单规则与利润预估已完成）、断货风险 / 低于安全库存（每日，复用 `EcomReplenishService` 的补货建议 / 采购建议）、新差评（`EcomReviewService.ReviewCreatedEvent`，3 星及以下）、买家消息超时（每 15 分钟）、被跟卖 / 排名大跌 / 被下架（`EcomMonitorService.AlertsCreatedEvent`）、店铺授权失效 / 渠道同步失败（`EcomSyncService.writeLog` 失败时发 `SyncFailedEvent`）、头程签收（`EcomInboundService.InboundSignedEvent`）/ 超期（每日）、广告 ACOS（每日，近 7 天）/ 预算耗尽（每 15 分钟）、FBA 索赔临近截止、退货率异常、竞品低价（每日）。每个来源声明字段（名称、类型、字典、样例值）、实时监听或扫描、取最近真实事件（试运行） |
| 条件与范围 `AutoConditions` / `AutoOperator` | 字段 + 运算符 + 值，条件组「全部 / 任一满足」加一层子组，在 Java 中计算并生成判断说明（枚举取值按字典名称显示）；范围为店铺、平台、站点、SKU、标签 |
| 动作 `action/*` | 通知（经 framework `ChannelMessageSender`：站内消息 + 选定的钉钉 / 企业微信 / 飞书应用消息）、群机器人（framework 新增 `ImRobotSender`，系统模块 `SysImRobotSender` 实现）、Webhook（`AutoWebhookClient`：HMAC-SHA256 签名、5 / 10 秒超时、5xx 重试 3 次）、待办、挂起 / 打标签 / 指定仓库物流（经 `EcomOrderOpsService`、`EcomOrderTagService`、`EcomOrderBatchService`）、调价（经 `EcomPriceChangeService.applyPrices`，改价来源新增 `PriceChangeSource.AUTOMATION`，可仅建议）、采购计划草稿（`EcomPurchasePlanService`）、售后工单（`EcomCsTicketService`）、暂停活动 / 调整竞价预算（`EcomAdChangeService`，没有广告接口的店铺只改本地） |
| 引擎 `AutoEngine` / `AutoDispatcher` / `AutoRuleCache` | 业务事务提交后先读本机规则缓存（60 秒，修改规则时失效），有相关规则才 `@Async` 执行；范围 → 条件 → 防抖（同一规则同一对象 N 小时，扫描类至少 24 小时）→ 每日上限（锁定规则行检查后写入 `RUNNING` 日志占用名额，多实例之间也有效）→ 以规则创建人身份（`AutoRunAs`）逐个执行动作，单个失败不影响其他；动作不在事务中执行，外部调用都在事务外；重试按动作 `id` 找到原动作 |
| 规则 / 日志 / 待办 | `ecom_auto_rule`（范围、条件、动作存 JSON，密钥 `CredentialCipher` 加密、返回掩码）、`ecom_auto_log`（事件与动作结果 JSON，可重试失败的动作）、`ecom_auto_todo`（首页 `TodoProvider` 与看板 `EcomDashboardTodoProvider` 显示） |
| 模板与试运行 | `AutoTemplates` 14 个内置模板一键创建（通知 / 待办发给店铺负责人和创建人）；试运行用最近日志中的事件、当前真实数据或样例数据模拟，只说明将执行的动作 |
| 定时任务 | `ecom.autoScanFrequent`（`0 */15 * * * *`）、`ecom.autoScanDaily`（`0 30 8 * * *`，参数 `keepDays=90` 清理日志），只扫描有启用规则的触发器 |

表结构见 `init.sql` 末尾「第五轮：自动化规则中心」段；字典 390–395（`ecom_auto_trigger`、`ecom_auto_action`、`ecom_auto_result`、`ecom_auto_action_status`、`ecom_auto_todo_status`、`ecom_auto_category`），`ecom_price_change_source` 增加 `AUTOMATION`。新增触发器 / 动作的步骤见官网开发文档「自动化规则中心」。

- 演示数据：`AutoDemoContributor`（order 190）从模板创建 12 条启用的规则（限定演示店铺）和 2 条自定义规则（且 / 或条件、停用的 Webhook），用演示数据中的真实对象生成近 14 天的执行日志（成功、部分成功、失败、防抖跳过、条件不满足、达到上限）和待办；日志只是历史记录，不实际执行动作。
- 测试：`EcomAutomationTests`（目录与模板、校验与密钥加密、条件且 / 或与范围、订单写入后异步执行与 Webhook 签名重试、单个动作失败不影响其他与重试、防抖与上限、调价 / 仅建议、采购计划、广告动作、新差评建工单、监控预警、试运行无副作用、扫描类立即执行）。

### 亚马逊消息通知

代码在 `ecom/notify`，接口 `/ecom/amz-notify`，页面 `views/ecom/amz-notify`（菜单「运营管理 → 店铺管理 → 亚马逊通知」，权限 `ecom:amzNotify:*`），语言包 `ecomNotify.js`。亚马逊把变化投递到卖家自己的 SQS 队列，系统每分钟收取一次，订单、报告、报价、库存不必等定时同步。

- **队列**（`ecom_amz_notify_channel`，每个店铺一个）：队列 ARN、区域、访问密钥（`CredentialCipher` 加密，只写不读）。队列必须是标准队列，访问策略允许亚马逊账号 `437568002678` 执行 `sqs:SendMessage`、`sqs:GetQueueAttributes`；访问密钥只需要该队列的 `sqs:ReceiveMessage`、`sqs:DeleteMessage`、`sqs:GetQueueAttributes`。SaaS 模式下不同租户不能共用一个队列（通知只会被先收取的租户处理）。
- **目的地与订阅**（`AmazonNotificationsClient`，Notifications API v1）：目的地、取消订阅是免授权接口，用 `client_credentials` + `sellingpartnerapi::notifications` 换取令牌（`AmazonSpConnector.grantlessHeaders`），创建订阅用店铺授权。订阅属于卖家账号，同一账号的多个站点店铺配置一个队列即可；该类型已投递到其他目的地时不接管，提示先取消。`LISTINGS_ITEM_STATUS_CHANGE` 亚马逊只支持 EventBridge，订阅后要在 AWS 中关联合作伙伴事件源，并建规则转发到同一个队列（报文外层的 `detail` 会自动去掉）。
- **SQS**：没有引入 AWS SDK，`SqsClient` 直接用 JSON 协议，`AwsSigV4` 签名（`AwsSigV4Tests` 用 AWS 公开的签名测试向量验证）。长轮询只等 1 秒，队列取空即结束。
- **处理**（`AmzNotificationService`，定时任务 `ecom.amzNotifyPoll`）：按通知 ID 去重写入 `ecom_amz_notification` → 按店铺 + 类型合并交给 `AmzNotificationHandler` → 处理完成才从队列删除。店铺按通知中的卖家 ID + 站点 ID 查找（`AmzStoreLocator`）；失败的隔 2、4、8、16 分钟重试，5 次后只能在页面重新处理；`latestOnly` 的类型同一对象只处理最新的一条（SQS 不保证顺序）。日志默认保留 30 天（`ecom.amzNotifyClean`）。

| 通知 | 处理 |
|---|---|
| ORDER_CHANGE | `EcomSyncService.sync` 增量同步：同一批每个店铺只同步一次，距离上次同步不到 3 分钟时推迟（searchOrders 限速），事件之后已同步过的不再同步 |
| ANY_OFFER_CHANGED | 写竞品价格快照（`EcomCompetitorPriceService.saveApi`），更新 ASIN 监控的卖家数、售价，卖家数增加时按跟卖预警 |
| REPORT_PROCESSING_FINISHED | 立即 `AmzReportService.poll`，非本系统创建的报告忽略 |
| FEED_PROCESSING_FINISHED | 立即查询 VAT 发票上传的结果，非本系统提交的忽略 |
| FBA_INVENTORY_AVAILABILITY_CHANGES | 按站点更新平台仓库存快照和 FBA 库存健康的数量 |
| LISTINGS_ITEM_STATUS_CHANGE | 更新在线商品状态 |
| FULFILLMENT_ORDER_STATUS | 立即同步对应的多渠道配送单 |

新增一种通知：在 `AmzNotificationType` 登记（报文版本、是否 EventBridge、是否只取最新）和字典 `ecom_amz_notification_type`，在 `AmzMessage.parse` 中取对象标识，实现一个 `AmzNotificationHandler`（要能重复执行）。

### 亚马逊多渠道配送

代码在 `ecom/mcf`，接口 `/ecom/mcf`，页面 `views/ecom/mcf`（菜单「物流管理 → FBA → 多渠道配送」，权限 `ecom:mcf:*`），语言包 `ecomMcf.js`。其他平台的自发货订单（以及手工单、补发单）用某个亚马逊店铺的 FBA 库存配送，入口在「包裹打单」（待打单的包裹）和「平台订单」（待打单、缺货的订单）的「FBA 配送」。接入方式与海外仓出库相同：配送单（`ecom_mcf_order`）对应一个包裹，拿到运单号后包裹走现有的发货流程。

- **接口**：`AmazonOutboundClient`，Fulfillment Outbound API v2020-07-01。2026-07-04 版已发布，旧版在官方文档中标为旧版但没有下线日期；以后迁移只改这个类。
- **SKU**（`McfSourceResolver`）：包裹中的物料按该亚马逊店铺「平台仓配送、单品」的在线商品换算成 SKU 与件数，要能整除多件装数量；有多个时优先选平台可售数量够的，可在页面改选。
- **提交**：先预览费用与时效（不产生费用），用户二次确认；提交时服务端重新预览，费用高于确认金额时不提交。登记配送单、把包裹发货仓改为该店铺的平台仓、检查系统库存在一个事务中完成，之后才调用亚马逊。超时、5xx 等结果不确定时按订单号查询，仍不确定的保持「提交中」由同步确认，不会重复下单；明确被拒绝的记为失败并恢复发货仓。
- **库存与费用**：库存只在包裹发货时从平台仓扣减一次，待打单的包裹占用平台仓的空闲库存。亚马逊把配送单也列为一张订单（销售渠道 NON_AMAZON），提交的订单号带前缀 `LMCF-`，`AmazonSpConnector` 拉取订单时按卖家订单号识别并跳过，不会再次导入出库。预估费用折算本位币后作为包裹运费计入订单物流成本；亚马逊结算中的实际配送费记在亚马逊店铺名下，不会自动冲减预估数。
- **拦截**：`McfPackageGuard` 在打单、填写运单号、取消、合并、拆分、改发货仓前检查，已提交的包裹要先取消配送单。订单被买家或本地取消、包裹随之取消时，下次同步自动请求亚马逊取消。
- **同步**：定时任务 `ecom.mcfSync` 每 15 分钟，或收到 `FULFILLMENT_ORDER_STATUS` 通知时。亚马逊拆成多个包裹时，包裹用第一个运单号，全部运单号记在配送单上；只配送了一部分（CompletePartialled）的为「需人工处理」，可按整单发货或结束配送单。

### VAT 发票

代码在 `ecom/vat`，接口 `/ecom/vat-invoice`，页面 `views/ecom/vat-invoice`（菜单「财务管理 → 平台结算 → VAT 发票」，权限 `ecom:vatInvoice:*`），语言包 `ecomVat.js`。

- **卖家税号**（`ecom_vat_profile`）：按站点维护税号、开票名称地址和发票号前缀，店铺主体不同时可为店铺单独维护（优先于站点通用的）。发票号 = 前缀 + 6 位流水，在开票事务中对税号行加锁取号，回滚时流水一起回退，保证连续；流水号只能改大，前缀不能与其他税号信息相同。
- **开票**（`VatInvoiceService`）：订单已发货、税种为 VAT / GST、不是平台代扣代缴（代扣代缴的由平台开票）。税率、税额取订单上的税务字段，口径同 `EcomOrderTax`、不扣退款；明细按各行（商品 + 运费 + 税 − 优惠）的比例分摊，尾差放在最后一行。一张订单只开一张发票（开票先锁定订单，唯一约束 `uk_ecom_vat_invoice_uniq`），买卖双方、金额、明细存快照，开票后不能修改、删除；退款开贷项发票，合计不超过发票金额，税额按累计比例计算、全部贷完时与原发票一致。
- **PDF**（`VatInvoicePdf`）：内容固定为英文，第一次生成后存到附件目录，下载、上传用同一份。服务端生成 PDF 用契约 `framework/print/PdfPrinter`（system 模块的 `JasperPdfPrinter` 实现，走 `PrintService` 的默认版式，平台可为模板标识 `ecom.vatInvoice` 上传 JRXML）；PDF 字体没有多数带变音符号的欧洲字母，会替换为拉丁转写（ä → ae、ł → l）。发票不经过前端组装，因此不在 `PRINT_TYPES` 中登记，「打印模板」的字段、列设置对它不生效。
- **上传**（`VatUploadService`，定时任务 `ecom.vatUpload` 每 2 分钟）：只有亚马逊欧洲站可用，应用需要「税务发票」受限角色。Feed 类型 `UPLOAD_VAT_INVOICE`，发票信息放在 `feedOptions`（`metadata:OrderId`、`metadata:InvoiceNumber`、`metadata:DocumentType`，贷项发票另需 `metadata:TransactionId`，取自 VAT 发票数据报告的 transaction-id 列，需人工填写）；不传金额，避免与亚马逊的计算差一分被拒绝。每张间隔 3 秒，轮询处理报告后记录结果，收到 `FEED_PROCESSING_FINISHED` 通知时立即查询。
- **通用 Feeds 客户端**：`ecom/feed/AmazonFeedsClient`（Feeds API 2021-06-30），提交内容、查询状态、下载处理报告，其他 Feed 类型直接使用。

### 亚马逊透明计划

代码在 `ecom/transparency`，接口 `/ecom/transparency`，页面 `views/ecom/transparency`（菜单「商品管理 → 商品资料 → 透明计划」，权限 `ecom:transparency:*`），语言包 `ecomTransparency.js`。

公开的 SP-API 没有申请、下载透明码的接口（订单、购买面单接口中只能查看或提交已贴的码），因此透明码由人工从亚马逊透明计划后台下载后导入，这里负责登记、分配和打印。

- **登记**（`ecom_transparency_sku`）：在线商品加入透明计划，可填写 GTIN 和余量预警数。停用表示已退出，不再分配。
- **导入**：前端从 csv / txt / xlsx 中识别透明码后提交，格式由 `TransparencyCodes` 校验——亚马逊生成的 `AZ:` / `ZA:` + 26 位，或品牌自有序列号 SGTIN（`(01)` GTIN `(21)` 序列号，GTIN 与登记的不一致时不导入）。码在租户内唯一，已存在的（含其他 SKU 的）跳过。
- **分配打印**：锁定 SKU 后按导入顺序取可用的码改为已使用，之后不会再分配；补打只能重印原批次的同一批码并累计打印次数；损坏、丢失的标签作废。标签模板 `label.transparency`（`utils/labels.js`），码制为 Data Matrix，由 `utils/dataMatrix.js` 生成（ECC 200 正方形符号，没有引入新的依赖），「打印模板」中其他标签也可选用。
- **预警**：分配后和每天的定时任务 `ecom.transparencyWarn` 检查，低于预警数时给有分配打印权限的用户发站内消息，每个 SKU 每天一次。

### 亚马逊 A+ 页面

代码在 `ecom/aplus`，接口 `/ecom/aplus`，页面 `views/ecom/aplus`（菜单「商品管理 → 刊登定价 → A+ 页面」，权限 `ecom:aplus:*`），语言包 `ecomAplus.js`。接口为 A+ Content API 2020-11-01 与 Uploads API 2020-11-01（`AmazonAplusClient`），应用需要「商品刊登」角色，店铺需要品牌备案。

- **内容**：`ecom_aplus_content.document_json` 按亚马逊的 `contentDocument` 原样保存。页面能编辑的模块在 `views/ecom/aplus/modules.js` 的 `MODULES` 中定义（图片标题与文字、单侧图片、三图文、四图文、对比表、文字、商品描述、公司徽标），其他类型（高级 A+、品牌故事等）只能移动、删除，内容和不认识的字段原样提交，不会丢失。增加一种模块在 `MODULES` 中登记字段与图片尺寸即可。正文每行一段，没有改动的段落保留加粗等格式，改动过的去掉格式（格式按字符位置记录）。
- **图片**：`createUploadDestinationForResource` 取得上传标识和地址，地址的查询参数作为表单字段、图片放最后 POST 上传；亚马逊只返回标识，本地留一份（`ecom_aplus_image`）用于预览。前端校验不小于模块要求的尺寸，按比例居中裁剪。
- **流程**：编辑保存在本地（`dirty` = 1）→ 校验（`validateContentDocumentAsinRelations`，返回 200 不代表通过）→ 保存到亚马逊（草稿，整体替换关联的 ASIN）→ 提交审核。内容标识在创建后立即记录，后面的步骤失败时重试不会重复创建；审核中不能修改；已发布的可从全部 ASIN 撤下。亚马逊没有删除接口，只能删除本地草稿和亚马逊上已不存在的。
- **同步**：手工按店铺同步，或定时任务 `ecom.aplusSync` 每小时更新有审核中页面的店铺。状态取自列表接口，只有更新时间变化的才重新取内容；本地有未保存的修改时不覆盖。审核有结果时发站内消息；接口不返回未通过的原因，要到卖家后台查看。

## 财务管理

代码在 `modules/fin`，前端 `views/fin`、`components/fin`。

| 功能 | 说明 |
| --- | --- |
| 会计科目 | `init.sql` 预置企业会计准则常用科目。一级 4 位，下级在上级编码后加 2 位，类别、方向继承上级；凭证只能用末级科目；已使用的科目不能删除，也不能再增加下级 |
| 凭证 | 未审核 → 已审核 → 已记账，制单人不能审核自己的凭证（超级管理员除外），只有已记账的进入账簿和报表。至少两条分录、每条只填借或贷、借贷平衡；分录可带部门（预算按部门统计）。凭证号按期间连续编号（记-0001），由 `fin_period.voucher_seq` 分配 |
| 凭证科目设置 | 「期末与设置 → 凭证科目设置」按用途分组（往来、存货与成本、收入与费用、税费、资产、期末）列出自动凭证使用的科目，未设置的显示预置科目；存货、收入、成本可按物料分类，其他入库 / 其他出库的对方科目可按收发类别分别设置（如福利领用 → 应付职工薪酬、研发领用 → 研发支出，未设置时同待处理财产损溢）。只影响之后生成的凭证。权限 `fin:accountRule:list/edit` |
| 期末结账 | 本期凭证必须全部记账、之前的期间必须已结账；结账时自动生成并记账「结转损益」凭证（损益类余额转入本年利润），12 月结账时再把本年利润的累计余额转入利润分配，之后本期不能再录入修改凭证。反结账从最后一个已结账期间开始，并删除结转凭证 |
| 期间锁 | 业务单据也受期间约束（`framework/period/BizPeriodGuard`，由 `FinBizPeriodGuard` 实现）：业务日期所在期间已结账时，不能再确认出入库、盘点，不能新增删除收付款、应收应付；期间已核算成本（或为存货期初所在期间）时，不能再发生库存变动，需要先撤销成本核算。调拨不影响成本，只受结账限制 |
| 启用向导 | 「期初余额」的第一个页签按顺序列出上线需要准备的期初数据及完成情况（`GET /fin/opening/summary`）：会计科目与凭证科目、科目期初（是否平衡）、期初库存、存货期初、期初往来（与应收账款、应付账款科目期初核对）。期初库存导入（`WmsOpeningStockService`）按仓库（编码或名称）、库位编码、物料编码、批次、序列号、数量逐行校验，全部通过后按仓库生成已确认的「期初入库」单（入库类型 `OPENING`，每张最多 500 行），业务日期为启用期间的前一天，之后存货期初的数量按库存流水自动带出；启用期间及之后已核算成本时不能再导入。期初往来导入按客户 / 供应商的编码或名称生成手工应收 / 应付单（`FinOpeningSetupService.importBills`），任何一行出错整批不导入 |
| 期初余额 | 科目期初：录入末级科目的借方 / 贷方余额，借贷必须平衡，合并到余额表、明细账、资产负债表的期初；已有结账期间后不能修改。存货期初：选择启用期间，数量按之前的库存流水推算，录入金额（或单价），保存为启用期间上一期的成本结果，启用期间核算时作为期初；页面对比存货期初金额与原材料、库存商品的科目期初。核算过成本后不能修改 |
| 账簿与报表 | 科目余额表（上级汇总下级、试算平衡）、明细账（滚动余额）。财务报表（`FinFinancialStatementService`）格式参照《小企业会计准则》（会小企01 / 02 / 03表），带行次：资产负债表左右两栏、期末 / 年初余额，未分配利润含未结转的本年损益，成本类科目余额计入存货；利润表本月 / 本年累计 / 上年同期累计，不含结转损益凭证，另有本年各月利润趋势。报表行在 `FinancialTemplate` 中定义：科目行按编码前缀取末级科目余额（每个科目只计入第一个匹配的行），兜底行收纳未列示的同类科目以保证报表平衡，其中项只展示，合计行按行相加减；每行返回构成科目，页面点击金额可查看取数公式、构成科目、明细账和凭证。附资产负债率、流动 / 速动比率、毛利率、净利率等指标。销售成本在月末成本核算时结转，所选月份有营业收入但尚未成本核算（或成本结转凭证未记账）时，利润表返回 `warning`（`FinCostService.costWarning`，按 `fin_cost_run` 和结转凭证的状态判断），页面在利润表上方提示利润仅供参考；可打印（模板标识 `fin.balanceSheet` / `fin.incomeStatement` / `fin.cashFlow`）、导出 Excel |
| 应收应付 | 销售出库 / 退货、采购入库 / 退货确认时自动生成，退货为红字负数；平台订单出库生成的销售出库单同样生成店铺客户的应收单，退货退款入库生成红字应收，平台结算确认后按净额生成收款单核销（见「跨境电商」）；运费也生成应收应付。**采购运费**：采购入库可填写运费，付给供应商（代垫，默认）或承运商（本公司承担，只能选物流公司），都只生成一张采购运费应付单（来源 `PURCHASE_FREIGHT`），不另生成费用支出单，运费只计一次。入账方式记在入库单上（`scm_trade_doc.freight_cost`，`PurchaseFreightCost`）：供应商代垫的始终计入存货成本；本公司承担的按业务参数「本公司承担的采购运费计入」（`scm.purchaseFreight.cost`，前端可读）——**存货成本**（默认，企业会计准则的一般做法）按各行不含税金额分摊（`ScmFreights`，`scm_trade_doc_item.freight_share`）计入实时库存成本和月末成本核算的采购金额，凭证 借 存货（按物料分类）/ 贷 应付账款-承运商；**当期费用**（商品流通企业进货费用金额较小时的简化做法）不分摊（`freight_share` 为 0），应付单记录费用科目 `AccountRole.PURCHASE_FREIGHT`（默认销售费用 6601），凭证 借 该科目（带部门）/ 贷 应付账款-承运商；表单、详情按实际入账方式显示提示；采购退货按退货单价冲减，采购入库的运费不退。**销售出库、销售退货、采购退货的运费**（`TradeFreightEvent` → `FinFreightService`，与出入库同一事务）：出入库单记录运费、承担方（`FreightBearer`，往来单位一方的取值按单据种类表示代垫方向）、付给承运商的方式（`scm_trade_doc.freight_settle`，`FreightSettle`：**现付**选付款账户 `freight_account_id`，生成一张费用支出单（其他收支，`fin_io_doc.source_type/source_id/source_no` 记录来源出入库单，可互相联查；不能修改、删除，出纳确认后生成凭证）；**月结**选承运商（只列物流公司），生成承运商应付单）。销售出库本公司承担（默认）：现付为费用支出单「销售运费」借 销售运费（`SALES_FREIGHT`，默认 6601）/ 贷 付款账户，月结为承运商应付（来源 `SALES_FREIGHT`）借 销售运费 / 贷 应付账款；销售出库代垫运费（客户承担）：另生成客户的代垫运费应收单（来源 `SALES_FREIGHT`，不含税）借 应收账款 / 贷 代垫运费（`FREIGHT_ADVANCE`，默认 1221 其他应收款），付承运商现付为费用支出单「代垫运费」借 代垫运费 / 贷 付款账户，月结为承运商应付 借 代垫运费 / 贷 应付账款，代垫运费科目两边冲平，不是销售收入、不影响毛利，客户应收合计 = 货款 + 代垫运费；销售退货只有客户代垫（退货运费由客户先付、本公司承担）：红字应收（来源 `SALES_RETURN_FREIGHT`）借 销售运费 / 贷 应收账款，应收 = −（货款 + 代垫运费）；采购退货只有代垫运费（本公司替供应商垫付）：红字应付（来源 `PURCHASE_RETURN_FREIGHT`）借 应付账款 / 贷 代垫运费，应付 = −（货款 + 代垫运费），付承运商现付 / 月结同销售出库代垫运费。往来单位的运费单据单独一张（收付款时一起勾选，往来汇总中的欠款即货款 ± 运费；并入货款单据会把不含税的运费混进收入 / 存货的凭证和毛利口径），生成的单据回写到出入库单（`freight_bill_id` 承运商应付、`freight_partner_bill_id` 往来单位单据、`freight_io_id` 费用支出单），详情显示「应收合计 / 应退合计 / 应付冲减合计（货款 + 代垫运费）」；运费不分摊到明细，不影响库存成本；部分入库的采购订单关闭时按订单口径结算的尾差生成「订单尾差调整」（`ORDER_ADJUST`，蓝字或红字，见供应链「采购订单」）；也可手工录入期初余额。生成凭证：应收 借 应收账款 / 贷 主营业务收入、销项税额；应付 借 原材料或库存商品（按物料分类；运费为销售费用）、进项税额 / 贷 应付账款。金额为 0 的单据生成时即为已核销，不生成凭证（批量生成时跳过），结账检查不提示。账龄分析按到期日分段，核销金额取截至查询日期的收付款，查历史日期的账龄也准确。**穿透联查**：应收应付单列表、收付款详情的核销明细、收付款表单、往来汇总明细中的来源单号可点击（公共组件 `components/common/SourceDocLink.vue`，来源类型与打开方式登记在同目录的 `sourceDocs.js`）：出入库单（含采购运费）在当前页面打开详情子页；订单尾差（订单）、冲账单跳转到对应页面并打开详情（页面用 `composables/useRouteOpen` 处理 `?id=`）；固定资产跳转后按单号筛选（`?keyword=`）；没有该页面的查看权限时只显示单号。新增来源类型时在 `sourceDocs.js` 登记，目标页面加 `useRouteOpen` |
| 出纳管理 | 「资金与费用 → 出纳管理」（`FinCashierService`）：资金日报列出各现金、银行末级科目在所选日期范围内的期初、收入、支出、余额和笔数；日记账按日期逐笔列出所选账户（可选上级科目，含下级；不选为全部现金和银行科目）的收支、来源单据（凭证来源和来源单号，如收付款、其他收支单、调拨）、对方科目和滚动余额，每日小计。对方科目按分录配对（`CounterAccounts`）：凭证分录按行号累计借贷，每回到平衡结束一组，取同组中方向相反的分录科目，因此一张凭证中依次记录的多笔业务（如调拨本金 借 转入账户 / 贷 转出账户与手续费 借 财务费用 / 贷 支付账户）各行显示自己的对方科目，一借多贷、多借一贷显示全部对方科目；同组两边都有多行时，金额唯一相等的一一对应。数据来自凭证（按凭证日期），默认包含未审核、未记账的凭证以便出纳掌握实时余额，可勾选「只看已记账」；还没有生成凭证的收付款在页面顶部提示。权限 `fin:cashier:list` |
| 账户调拨 | 银行账户之间、银行与现金之间转账，字段：日期、转出 / 转入账户、金额、手续费（可为 0）、手续费支付账户（`fin_fund_transfer.fee_bearer`，`FeeBearer`，字典 `fin_fee_bearer`：转出账户支付 / 转入账户支付，默认转出，手续费为 0 时不起作用）、经办人（用户，可空）、票据号码（转账回单号、支票号等，可空）、备注；凭证号显示系统生成的凭证（可点开），不另设手工凭证号。凭证：借 转入账户 / 贷 转出账户（调拨金额）；有手续费时另记一组分录 借 财务费用 / 贷 手续费支付账户（摘要带「手续费」），所以出纳日记账、资金日报和银行对账中手续费是支付账户单独的一笔支出（合计效果：转出账户支付时转出 金额 + 手续费，转入账户支付时转入 金额 - 手续费，此时手续费须小于金额）。手续费计入财务费用，利润表、科目余额表、预算执行、现金流量表等按凭证统计的报表自然包含；其他收支的「收支汇总」不按凭证统计，把期间内的调拨手续费作为一行支出单列（`IoRequests.SummaryRow.transferFee`，明细 `/fin/io/lines?transferFee=true`，点击单号跳转到账户调拨详情）。删除调拨时删除凭证（须未审核）；调拨不能修改 |
| 其他收支 | 「资金与费用 → 其他收支」（`FinIoService`、`FinIoCategoryService`，`/fin/io`，前端 `views/fin/income-expense`）：**其他收入单**（废料销售、佣金、房租收入等，单号规则 `SR`）和**费用支出单**（房租、水电、差旅、招待、快递、工资等直接支付的费用，`ZC`）是同一张单据（`fin_io_doc.direction` IN / OUT，`FundDirection`），字段：日期、票据编号、关联单位（可空：客户 / 供应商选资料，其他直接填名称）、结算方式（业务字典，不能选票据）、结算账户（现金 / 银行末级科目）、费用部门（支出）、备注，明细为收支类别 + 金额 + 备注。待确认时可修改、删除；确认时同一事务生成凭证（未审核，来源 `INCOME_EXPENSE`）：收入 借 结算账户 / 贷 各类别科目，支出 借 各类别科目（带部门，计入部门预算执行）/ 贷 结算账户，客户 / 供应商记入类别分录的辅助核算；凭证进入出纳日记账（日记账显示来源单据）和资金日报。取消确认删除未审核的凭证（已审核须先反审核，已记账不能取消，可红字冲销），凭证不能在凭证管理中直接删除；业务日期所在期间已结账时不能办理。**收支类别**（`fin_io_category`）不用业务字典而是单独的基础资料表：每个类别要标明收 / 支并关联一个末级会计科目（字典数据没有这两个字段），每个租户一份（新租户由 `FinTenantInitializer` 从平台复制，科目按 ID 映射），一级；同一方向下名称唯一，已使用的不能删除、不能改方向，可停用；被类别或收支单引用的科目视为已使用。内置类别：收入 废料销售、佣金收入、房租收入（其他业务收入 6051）、其他收入（营业外收入 6301），支出 差旅费 660204、业务招待费 660206、办公费 660202、房租（租赁费 660208）、水电费 660207、快递费 660209、工资 660201、银行手续费 6603、其他支出 6711。查询：「收支汇总」按期间、收 / 支汇总各类别的笔数和金额（已确认），账户调拨的手续费在支出最后单列一行（见「账户调拨」），点击类别看明细。审批不接入：收支单由出纳按实际收付登记，员工垫付需要审批的走费用报销。**业务单据生成的费用支出单**（`FinIoService.createGenerated`）：销售出库、采购退货现付的运费生成待确认的费用支出单，记录来源单据（`source_type` 为 `SALES_OUT` / `PURCHASE_RETURN`，列表、详情的来源单号可点击打开出入库单，关键字可搜来源单号），金额与来源一致，不能修改、删除，可确认、取消确认；类别取内置类别（`fin_io_category.code`，`IoCategoryCode`：「销售运费」默认 6601、「代垫运费」默认 1221，与凭证科目设置的销售运费 / 代垫运费默认值一致，可修改名称和科目，不能删除、不能改方向）。权限 `fin:io:list/add/edit/remove/confirm`，收支类别维护 `fin:io:category` |
| 资金计划 | 从现金和银行存款的当前余额（期初 + 全部凭证）出发，按周 / 月汇总预计流入（未核销应收、计划项）和流出（未核销应付、待付款报销、计划项），计算各期期末余额并标出资金缺口；到期日已过的单独列为「已逾期」。计划项录入应收应付之外的预计收支 |
| 辅助核算 | 辅助核算项目为部门、客户、供应商、项目、存货（`fin/model/AuxItem`），在「会计科目」上设置（可多选，下级科目默认沿用上级，科目已使用后也可修改）。手工凭证使用该科目时这些项目必填，录入时按科目自动显示；部门始终可填，其他未设置的项目可通过「+ 辅助核算」添加，同一条分录的各项目可同时填写（分录上各占一列 `dept_id`、`customer_id`、`supplier_id`、`project_id`、`material_id`）。业务生成的凭证（应收应付、收付款、预收预付、期末调汇）按单据自动带出，不受科目设置约束。内置的应收账款、预收账款按客户，应付账款、预付账款按供应商核算。「账簿查询 → 辅助核算」按任一项目 + 科目查询本期发生额和期末余额 |
| 收付款 | 核销同一往来单位的单据，可用红字单据（退货、冲账单）冲抵，金额 = 核销合计 − 冲抵的预收预付（实收实付，冲抵后可以为 0：如欠款 1000 与冲账 -1000 合在一张单上，必须有核销明细，凭证为往来科目一借一贷的冲抵分录；表单中还没有填写核销金额时，提交时按本次金额自动核销）；生成凭证 借 银行存款 / 贷 应收账款（付款反之）。删除未生成凭证的收付款会恢复核销金额。新增时列出未核销单据（按单据日期从早到晚）并默认全部勾选，「本次收款 / 付款」默认为勾选单据的未核销合计，可修改；「自动核销」把该金额先冲抵红字单据、再按单据日期（同日按到期日）从早到晚分配到勾选的单据（前端 `components/fin/fin.js` 的 `allocateSettle`）；红字单据的冲抵总额不超过勾选的蓝字余额合计（`offsetRed`，按单据日期从早到晚，冲不完的留待下次），「全部核销」（`settleAllAmounts`）同样处理，保证核销合计不为负数。付款审批的金额变量 `amount` 是实际付出的本位币（核销 + 多付转预付，外币按收付款汇率），不能只取核销合计。本次金额大于核销合计时多出的部分须勾选「转为预收 / 预付款」，同一事务调用 `FinAdvanceService.create` 生成预收预付单（`fin_settlement.advance_amount` / `advance_id`，付款审批通过后才生成；删除收付款单时一并删除），小于核销合计时不能保存。外币收付款的本次金额、核销、折让都是原币，多收 / 多付转为同币种、按收付款汇率登记的预收预付单（`advance_amount` 为原币）。核销明细、折让、多收的本位币折算见 `ForeignAmounts`：按单据记账汇率，原币核销完时取剩余本位币；实收实付按收付款汇率，差额在凭证中计入财务费用（汇兑损益）。**冲抵预收预付**（issue #50）：表单列出该单位未冲抵完的预收 / 预付款（`GET /fin/settlement/{kind}/advances`，只能勾选与核销单据同币种的），勾选并填写冲抵金额（`SettlementRequest.advances`，登记在 `fin_settlement_advance`），本次实收实付 = 核销合计 − 冲抵合计（`fin_settlement.advance_offset`），不能与多收转预收同时使用；冲抵金额按单据日期分配到蓝字单据（`fin_settlement_item.advance_offset`，明细的核销金额只记实收实付的部分，账龄等读取核销明细的口径不变）。生效时同一事务先调用 `FinAdvanceService.applyForSettlement`（与预收预付页面的冲抵共用校验、核销和外币折算，冲抵记录 `fin_advance_apply.settlement_id` 关联收付款单，不单独生成凭证），再核销实收实付和折让；收付款凭证合并为 借 银行存款、收款折让、预收账款（冲抵部分，按预收汇率）/ 贷 应收账款（付款反之），外币汇率差计入财务费用，生成后冲抵记录的 `voucher_id` 指向该凭证（凭证删除时清空）；删除已生效的收付款单（凭证未生成或已删除）时用 `revokeForSettlement` 撤销冲抵。**草稿**（issue #50）：业务参数「收付款先存草稿」（`fin.settlement.draft`，默认关闭，前端可读）开启后，新建的收付款保存为草稿（`ApproveStatus.DRAFT`，不核销，不进入对账单、往来汇总、账龄和凭证），可修改（`PUT /fin/settlement/{kind}/{id}`）、删除，「确认」（`POST .../{id}/confirm`，权限 `fin:{receipt,payment}:confirm`）后才核销、冲抵预收预付、多收转预收预付；表单的「保存并确认」等同保存后确认（请求带 `confirm: true`，需要确认权限）；关闭时保存即生效（与原来一致，只需新增权限）。付款发布了审批流程时，确认即提交审批（按最新余额校验后为审批中，审批金额为实付 + 多付转预付），审批通过后才核销和冲抵；驳回 / 撤回后为已拒绝，可以修改（开启草稿时回到草稿再确认，未开启时保存即再次提交）或删除。已生效的单据仍按原规则：凭证未生成（或已删除）时可删除并恢复核销。电商平台结算确认时按净额生成的收款单（核销店铺客户的应收，平台费用作为折让，多出的部分转预收）也经过 `FinSettlementService.create`（见「跨境电商 → 平台结算」） |
| 核销折让 / 抹零 | 客户临时要求的优惠、抹零不改出入库单：核销明细填写折让（`fin_settlement_item.discount`，与单据同号，核销金额 + 折让 ≤ 未核销，核销金额可为 0 即整笔抹去），单据的已核销同时累加折让并记入 `fin_bill.discount_amount`（同一单据多次收付款时累计，作废 / 删除收付款时扣回），收付款单汇总 `discount_amount`；应收应付列表在金额旁显示「应收净额 / 应付净额」= 金额 − 折让（`FinBill.getNetAmount()`，只用于显示，不入库；未核销余额仍为 金额 − 已核销）和折让金额，往来汇总单列折让累计、展开的未核销单据显示折让和净额（issue #89）；账龄、往来对账单按核销 + 折让冲减余额。凭证：收款 借 银行存款、收款折让（`AccountRole.RECEIPT_DISCOUNT`，默认财务费用 6603，可在凭证科目设置中改为销售费用等）/ 贷 应收账款；付款 借 应付账款 / 贷 银行存款、付款折让（`PAYMENT_DISCOUNT`，默认财务费用）。外币单据的折让按原币录入（`fin_settlement_item.discount_fc` / `fin_settlement.discount_fc`），按单据记账汇率折算为本位币的折让（`discount`），折让科目按本位币折让入账，汇兑损益只来自实收实付部分（与外币收付款相同）。收付款页面的「折让记录」标签页（`GET /fin/settlement/{kind}/discounts`，已生效的收付款）按日期、往来单位、单号 / 原单据号查询日期、单号、往来单位、原单据及来源、折让金额（外币另显示原币）、经办人（收付款制单人），可导出 Excel。折让对报表的影响（issue #89 / #93）：经营分析「销售毛利」、进销存「销售报表」列出「收款折让」并从销售金额中扣除（毛利 = 销售金额 − 成本），进货报表增加「付款折让」「扣折让后净进货额」，口径见「现金流量表、经营分析」和供应链「进销存报表」 |
| 冲账单 | 「应收应付 → 冲账单」（`FinOffsetService`，`fin_offset`，单号规则 `CZ`）：登记垫付运费、销售返利、三包赔偿等不付现金、用来抵扣往来款的项目（冲账项目为业务字典 `fin_offset_item`），字段：日期、方向（应收冲账 / 应付冲账）、往来单位、经办人、项目、金额、项目期间、票据编号、凭证科目（可空）、备注、制单人、复核人。待复核时可修改、删除；复核后生成红字应收 / 应付单（`BillSource.OFFSET`，到期日 = 冲账日期），收付款时勾选即可与欠款相抵（冲账金额大于欠款时只冲抵欠款部分，剩余留待下次）。复核时同一事务生成凭证（未审核）；升级前复核、还没有凭证的红字单据仍可在应收 / 应付管理中手动生成。取消复核（`FinBillService.deleteOffsetBill`）删除红字单据和未审核的凭证，须未核销；凭证已审核须先反审核，已记账不能取消。业务参数「冲账单复核人不能是制单人」（`fin.offset.reviewSeparate`，默认关，便于一个人操作的小公司）开启后复核时校验。凭证：应收冲账 借 冲账单上的科目（默认 `OFFSET_AR` 销售费用 6601）/ 贷 应收账款，应付冲账 借 应付账款 / 贷 冲账单上的科目（默认 `OFFSET_AP` 主营业务成本 6401，冲减成本）。不影响库存。权限 `fin:offset:list/add/edit/remove/review` |
| 挂接应付 | issue #95。应收的查询可勾选「挂接应付」（参数 `withAp=true`，只对应收生效，需要 `fin:ap:list`，没有时提示无权限）：把关联供应商（供应商资料中的关联客户）的应付按负数列入，净额 = 应收 − 应付。应收列表（`/fin/bill/ar`）同时列出关联供应商的应付单（金额、已核销等取负数，`linkedAp = true`，只读、不能勾选生成凭证），往来单位按关联的客户筛选；往来汇总（`/fin/bill/ar/summary`）每个客户另列「关联应付」（应付单余额 − 预付未冲抵，负数，`linkedAp`），净欠款扣除它，只有应付的关联客户也列出，展开明细有「关联应付」页签，行操作可直接对冲；账龄（`/fin/bill/ar/aging`）把应付按到期日计入同一分段（负数）；往来对账单（`/fin/partner-statement?kind=AR&withAp=true`）期初、期末为 应收 − 应付，关联供应商的应付单计入减少、付款 / 预付 / 对冲计入增加（明细 `linkedAp`，打印带关联供应商）。**信用额度不扣减关联应付**：应付在双方确认互抵之前不视为已回款，信用占用仍按应收余额（含未完成订单）计算；做了应收应付对冲后应收余额减少，占用随之释放 |
| 应收应付对冲 | issue #95。「应收管理 / 应付管理 → 应收应付对冲」页签（`FinNettingService`，`/fin/netting`，表 `fin_netting` / `fin_netting_item`，单号规则 `DC`，按钮 `fin:netting:add` / `fin:netting:remove`，内置给会计）：选择客户（必须有关联的供应商，`GET /fin/netting/candidates` 列出两边未核销的本位币单据），填写各单据的核销金额（与余额同号、不超过余额，红字单据可一起选，可「自动分配」：红字全部冲抵、其余按日期先后核销到较小一方的余额），应收合计须等于应付合计。保存即生效：单据增加已核销（条件更新，并发超额时整单回滚），生成凭证（未审核）借 应付账款（供应商辅助）/ 贷 应收账款（客户辅助），凭证来源 `NETTING`，不能单独删除；凭证未审核、期间未结账时可删除对冲单，恢复单据余额并删除凭证。外币单据不能对冲（先按收付款处理）。往来汇总按已核销自动反映；往来对账单的应收、应付各有一行「应收应付对冲」（减少），挂接应付时两行抵消；账龄截至查询日期的核销包含对冲。现有冲账单只生成单边红字单据，不适合互抵，所以单独提供对冲 |
| 固定资产 | 平均年限法，开始使用的次月开始计提，最后一个月计提剩余部分；上线前已使用的资产录入期初已计提月数和累计折旧。按期间计提生成凭证（借 折旧费用科目按部门 / 贷 累计折旧），必须按月顺序计提，可撤销最近一期。处置：当月减少当月照提折旧（需先计提处置月份）；凭证 借 累计折旧、固定资产清理 / 贷 固定资产，处置收入、清理费用通过固定资产清理，净损失转营业外支出、净收益转营业外收入；删除处置凭证后资产恢复处置前的状态 |
| 资产领用、归还、调拨 | 资产卡片有使用部门、使用人、存放地点。领用：闲置 → 在用；归还：在用 → 闲置，清空使用人；调拨：改变部门 / 使用人 / 地点（不填的保持不变，都不变时不允许）。每次变动（包括编辑卡片时改了部门、使用人、地点）记入资产履历。权限 `fin:asset:move` |
| 资产盘点 | 按使用部门、存放地点（模糊匹配）生成盘点单，快照账面的部门、使用人、地点；逐项录入相符 / 位置变化（填写实际部门、使用人、地点，与账面相同时须选相符）/ 盘亏，登记账外的盘盈资产。全部盘完后完成：位置变化的资产按实际调拨（记入履历），盘亏的资产按净值处置（生成处置凭证，净损失转营业外支出），盘盈的在固定资产中补登卡片。权限 `fin:assetCheck:list/add/edit/remove` |
| 低值易耗品 | 类别为「低值易耗品」的物料（不能启用序列号）按库存管理，入账在周转材料 1411。按部门领用（选择费用科目），确认后生成「部门领用」出库单（出库类型 CONSUME）；月末成本核算按实际单价一次摊销：借 费用科目（领用部门）/ 贷 周转材料。部门领用台账按期间汇总各部门各物料的数量和参考金额（最近一次核算单价，没有时取参考成本价）。权限 `fin:consumable:list/add/confirm/remove` |
| 成本核算 | 按物料的计价方法核算（物料上设置，默认月末一次加权平均，详见下方「存货计价方法」），必须逐月核算（首次核算、存货期初之后的第一期除外）。数量取仓库流水（按单据业务日期归属期间、不含调拨），采购金额取不含税金额（含订单优惠分摊、计入存货的运费和采购订单关闭时的尾差调整）。生成成本结转凭证：销售成本 借 主营业务成本 / 贷 存货（按物料分类）；低值易耗品部门领用 借 领用单的费用科目（领用部门）/ 贷 周转材料；填写了收发类别的其他出入库按「数量 × 本期单价」拆出，出库 借 / 入库 贷 凭证科目设置中该类别的对方科目（`OTHER_OUT_OFFSET` / `OTHER_IN_OFFSET`，未设置时同待处理财产损溢），其余其他出入库（盘盈盘亏、未填类别、移动加权 / 先进先出的计价差额）计入待处理财产损溢；组装拆卸 借 入库物料的存货科目 / 贷 出库物料的存货科目；存货科目金额和成本结果不受类别影响。有出库但单价为 0 的物料会提示补录存货期初。凭证未审核时可重新核算。代码在 `fin/service/cost`：`FinCostService` 只做期间校验、编排和保存，取数 `CostSourceLoader`（查询结果转为强类型的 `CostSource`）、计算 `CostCalculator`（纯计算，不依赖 Spring，单元测试在 lemon-fin 的 `src/test`）、凭证 `CostVoucherWriter`，逐笔计价 `MovingValuation` / `FifoValuation` |
| 存货计价方法 | 物料的「计价方法」（`wms/model/CostMethod`，字典 `wms_cost_method`）：月末一次加权平均（WEIGHTED）、移动加权平均（MOVING）、先进先出（FIFO），修改后从下一次核算生效。移动加权平均、先进先出的物料在核算时按出入库发生顺序（业务日期、流水顺序）逐笔计价（`MovingValuation`、`FifoValuation`）：采购入库按不含税金额入账，其他入库、销售退货按当时的成本（移动加权为当前平均单价，先进先出为最早批次的单价），采购退货按退货金额冲减（先进先出冲减最近的批次）；出库数量超过结存时按最近单价计价并记为欠数。逐笔计价得到期末结存后，本期出库总成本 = 期初 + 采购 + 其他入库 − 期末结存，按数量分摊到销售、其他出库（`fin_material_cost.unit_cost` 为本期出库的平均单价），所以出库总成本和期末结存与逐笔计价一致，同一期间内各出库之间按平均分摊。先进先出的期末结存批次保存在 `fin_cost_layer`，作为下一期的期初批次（与上期期末不一致时，如刚改为先进先出，以上期期末为一个批次）；撤销核算时一并删除 |
| 两套存货成本 | 仓库的**实时库存成本**（见仓库管理「实时库存成本」）随每次出入库按移动加权平均即时计价，用于库存查询的均价与金额、经营历史、进销存报表的销售成本和毛利、平台订单的商品成本与利润，供业务随时参考；**月末成本核算**按物料的计价方法（月末一次加权、移动加权、先进先出）在期末统一计算，结果写入 `fin_material_cost` 并生成成本结转凭证，财务报表、毛利分析、存货科目以它为准。两者口径不同（如月末一次加权的出库单价要到月末才确定），金额可能不一致，以月末核算为账面数 |
| 预算 | 年度 × 部门（或全公司）× 科目（可为上级科目，执行数按下级汇总）编制 12 个月预算；执行数取已记账凭证（不含结转损益），费用类取借 - 贷，收入类取贷 - 借。部门预算统计该部门**及其下级部门**的分录（部门树经 framework 契约 `DeptLookup` 由系统模块提供，与数据权限「本部门及以下」一致）；上下级部门都编制了预算时，上级的预算是含下级在内的总额度，下级的费用同时计入两者的执行数 |
| 预算控制 | 预算可设控制方式：不控制 / 超预算提示 / 超预算禁止。费用报销提交时，对适用的预算（全公司、报销部门本身及各上级部门的预算）分别校验：已执行 + 在途（该预算部门范围内审批中、待付款的报销）+ 本次超过全年预算的，提示或禁止 |
| 发票 | 登记销项 / 进项发票并勾稽应收应付单（勾稽合计 = 发票价税合计，单据累计不超过其金额），作废后释放；进项专票（含数电票专票）按期间认证。应收应付单中未勾稽的金额即「未开票收入 / 暂估应付」，可按截至日期汇总 |
| 数电票 | 发票类型增加数电票（专票 `E_SPECIAL`、普票 `E_NORMAL`）。导入：数电票 XML 文件（可多个，`EInvoiceXmlParser` 按元素名读取发票号码、开票日期、销售方 / 购买方、金额税额和明细行，禁用 DTD 防止 XXE）或税务数字账户导出的发票清单（Excel，前端解析后按行提交）。进项按销售方、销项按购买方的纳税人识别号（没有时按名称）匹配供应商 / 客户，已登记的发票号码跳过，任何一张出错整批不导入；明细行存 `fin_invoice_line`。导入的发票先不勾稽（`matched_amount` 记录已勾稽金额，列表可筛选「待勾稽」），可选自动勾稽（往来单位恰好有一张未开票金额等于发票金额的单据），之后手工勾稽（累计不超过发票金额）或取消勾稽。发票可上传版式文件（附件类型 `fin_invoice`）。不对接税局开票和查验接口 |
| 预收预付 | 收到客户预付款 借 银行 / 贷 预收账款，预付供应商 借 预付账款 / 贷 银行；发货、收货后冲抵应收应付单并核销（借 预收账款 / 贷 应收账款，借 应付账款 / 贷 预付账款）：可以在预收预付页面单独冲抵（立即生成转账凭证），也可以在收付款单中勾选一起冲抵（凭证并入收付款凭证，详情的冲抵记录显示收款单 / 付款单号，点击跳转到收付款页面打开详情（`SettlementPage` 用 `useRouteOpen` 处理 `?id=`），凭证生成前也能看出来源）；被收付款草稿或审批中的付款单选用的预收预付不能删除。客户信用占用扣减未冲抵的预收款。支持外币：登记时选币种、汇率（默认登记日期的记账汇率），`fin_advance.amount_fc` / `used_fc` 为原币，`amount` / `used_amount` 为本位币（原币 × 汇率）；外币预收预付只能冲抵同币种的单据，冲抵金额为原币（`fin_advance_apply.amount_fc`），预收预付按其汇率（冲抵完时取剩余本位币，记入 `fin_advance_apply.amount`）、单据按记账汇率折算（核销完时取剩余本位币，记入 `fin_advance_apply.bill_amount`），差额计入财务费用（汇兑损益）。预收预付属于非货币性项目，期末调汇不处理。加锁顺序：收付款单 → 应收应付单 → 预收预付单，后两者按 ID 排序 |
| 坏账、红字冲销 | 应收单生成凭证后可核销坏账（直接转销法：借 营业外支出 / 贷 应收账款，计入已核销）；无法支付的应付款（供应商注销等）同样可转销：借 应付账款 / 贷 营业外收入（`fin:ap:baddebt`）。已记账的凭证可红字冲销：生成同科目、同方向、金额为负的凭证；删除红字凭证后可重新冲销。预收预付、坏账、报销、借款生成的凭证不能直接删除 |
| 费用报销、借款 | 借款（备用金）审批（`fin_loan`）后付款记其他应收款，可现金还款；报销按明细选费用科目、项目，提交时做预算控制并审批（`fin_expense`），付款时先冲抵报销人的借款，差额付现（借 费用（部门、项目）/ 贷 其他应收款、银行） |
| 供应商对账 | 选择供应商和期间，汇总期间内还没有对过账的应付单（采购入库、退货、运费等，生成时快照）生成对账单，导出（Excel）发给供应商后「发送」标记为待确认；收到供应商回复后由内部人员「登记对账结果」（`POST /fin/statement/{id}/result`，权限同发送 `fin:statement:edit`）：确认（可同时登记供应商的发票号、金额、日期）或有异议（必填供应商意见），记录回复日期和登记人（`fin_supplier_statement.confirm_by`）。有异议的可删除后重新生成或核对后再次发送（不依赖供应商门户）。权限 `fin:statement:list/add/edit/remove` |
| 银行对账 | 导入银行对账单（流水号重复的跳过），与银行科目的凭证分录按金额相同、日期相差不超过 5 天自动勾对，也可手工勾对；生成余额调节表（账面 + 银收企未收 − 银付企未付 = 银行 + 企收银未收 − 企付银未付） |
| 增值税结转、结账检查 | 月末「增值税结转」：销项与进项相抵，差额转入未交增值税（进项大于销项时留抵），按未交增值税计提城建税 7%、教育费附加 3%、地方教育附加 2%（可调整，借 税金及附加）。结账前检查：之前期间已结账、凭证全部记账、试算平衡（不通过不能结账），应收应付 / 收付款已生成凭证、成本核算、计提折旧、增值税结转、银行对账（提示） |
| 资产采购 | 新增固定资产时填写供应商、进项税额，生成应付单（借 固定资产、进项税额 / 贷 应付账款）；不填供应商、已直接付款的选择付款账户（库存现金 / 银行存款），直接生成购置凭证（借 固定资产、进项税额 / 贷 付款账户，未审核）；都不填（捐赠、投资投入等）时不生成，需手工做凭证。期初资产不能选择供应商或付款账户 |
| 收发存汇总 | 「仓库 → 收发存汇总」（`GET /wms/stock/in-out`，`WmsInOutMapper`）：日期范围（默认本月，不超过一年）内各物料的期初、采购入库、销售退货、其他入库、销售出库、采购退货、其他出库和期末数量，按单据业务日期归属；不选仓库时不含调拨，选仓库时调入 / 调出计入其他入库 / 出库 |
| 往来汇总 | 应收管理 / 应付管理的「往来汇总」页签（`FinPartnerLedgerService.summary`，`GET /fin/bill/{ar,ap}/summary`、`/summary/total`，权限同应收 / 应付的查看）：一个往来单位一行，当前余额（本位币）：期初应收 / 应付（来源为期初 / 手工的单据的未核销余额）、单据余额（其他来源，红字退货、冲账单为负数）、预收 / 预付未冲抵余额（负数）、坏账核销（应付为无法支付转销，已计入单据的已核销，单列参考）、收付款折让累计（`fin_bill.discount_amount`，已计入已核销，单列参考），净欠款 = 期初 + 单据余额 + 预收预付；可按单位、编码或名称、负责销售（客户的 `owner_id`，供应商没有负责人）、只看有余额筛选，按净欠款降序，顶部为合计。与往来对账单一致：对账单截至今天的期末余额 = 净欠款 + 坏账核销（对账单不扣坏账；外币单据另有收付汇率与记账汇率的差额）。展开某单位显示未核销的单据（来源可穿透）、未冲抵的预收预付、最近的收付款（按权限）；行上可直接「收款 / 付款」（打开收付款表单并带出该单位）、「对账单」（跳转往来对账单并查询该单位，`?kind=&partnerId=&partnerName=`） |
| 往来对账单 | 「应收应付 → 往来对账单」（`FinPartnerLedgerService`，权限 `fin:partnerStatement:list`，另需应收或应付的查看权限）：客户 / 供应商在期间内的应收应付单（增加）、已生效的收付款和预收预付款（减少），期初余额、逐笔余额、期末余额；预收预付在收付日即冲减余额，冲抵应收应付单时不重复计入；坏账核销不在对账单中。可打印（模板标识 `fin.partnerStatement`）给对方签字盖章 |
| 库龄分析 | 「经营分析 → 库龄分析」（`FinStockAgeService`）：截至日期的结存按先进先出对应到最近的入库流水（结存来自最后几次入库），按入库距今天数分段（默认 0-30、31-60、61-90、91-180、181-365、365 天以上，可自定义），统计各段数量和金额（数量 × 截至期间最近一次核算的单价，没有时取参考成本价）；入库记录不足以覆盖结存时计入最老一段。不选仓库时统计全部仓库且不含调拨，选仓库时调入算入库；不含供应商寄售仓 |
| 现金流量表、经营分析 | 现金流量表（直接法）：已记账凭证中现金、银行科目的发生额按对方科目归类（一张凭证多个对方科目时按金额比例分摊，尾差计入最后一个参与分摊的科目，现金科目间划转不计）；付款核销了固定资产应付单（来源「固定资产」）的，按核销金额比例归入「购建固定资产支付的现金」，直接付款购入固定资产时凭证中的进项税额也归入该项，期初、期末现金余额同样只按已记账凭证（与资产负债表一致）。经营分析：销售毛利按物料 / 客户 / 月份汇总或按单据明细逐行列出（`components/fin/GrossMarginPanel.vue`；按月份时按月份先后排列，按物料、客户时按收入从高到低；成本 = 数量 × 当期加权平均单价，明细最多 5000 行）。口径与进销存「销售报表」相同（issue #93）：货款（整单优惠前）− 整单优惠（不含税，行上含税分摊额按行税率折算）= 销售收入（`revenue`，记账的主营业务收入）；销售金额（`salesAmount`）= 销售收入 − 本公司承担运费 − 收款折让 / 抹零 − 坏账核销；毛利（`profit`）= 销售金额 − 成本，毛利率 = 毛利 ÷ 销售金额。坏账核销（issue #38）：该销售出库单应收单上的 `bad_debt_amount` 按不含税折算：核销金额 × 该应收单 (价税合计 − 税额) ÷ 价税合计，与不含税的收入同一口径；用应收单自身的比例而不是固定税率，多税率、整单优惠的单据也准确；凭证中营业外支出仍是含税核销金额。本公司承担的运费：出库单上登记的本公司承担的运费；销售退货客户代垫的运费也计入。收款折让 / 抹零（issue #89）：该出库 / 退货单生成的应收单（货款，以及客户代垫运费 `SALES_FREIGHT`、退货运费 `SALES_RETURN_FREIGHT` 的应收单，按 `source_id` 关联出入库单）上的 `discount_amount`（多次收款累计，作废收款时扣回；外币单据已按记账汇率折算为本位币；字段 `settleDiscount`），与坏账同样按应收单的不含税比例折算，退货的红字应收单折让为负数（少退给客户，毛利增加）。运费、折让、坏账按行金额比例分摊到明细，都跟随出库单的业务日期归属（看每张单据的真实收益，坏账发生在以后的期间也会回到原单据所在期间），不按核销 / 收款日期；利润表中它们分别在销售费用、财务费用（`RECEIPT_DISCOUNT`，含税、按收款日期）、营业外支出，不在营业成本，利润表的毛利 = 销售收入 − 成本，因此与这里的毛利不同、按期间也不一定一致（页面说明中写明）。单据明细的调整项可「汇总到底部」（默认，行上为优惠前的货款，返回 `adjustments` 调整行，按关键字只列出单据的部分明细时按所列明细的比例）或「分摊到各行」（参数 `adjustMode`），合计（`total`）相同，见供应链「进销存报表」；存货对账比较原材料、库存商品的总账余额与成本核算期末金额，以及成本核算期末数量与库存流水不一致的物料 |

自动生成凭证用到的科目由「凭证科目设置」（`fin_account_rule`，用途见 `fin/model/AccountRole`）决定：业务代码一律通过 `FinAccountRuleService.accountId(AccountRole.X[, 维度取值])` 取科目，不再写科目编码。取科目的优先级为 用途 + 维度取值的设置（物料分类没有单独设置时依次取各级上级分类的设置）→ 用途的设置 → 预置科目编码（物料分类同样按最近的上级取预置值）（`AccountRole` 中的默认值，如半成品、成品的存货为库存商品 1405，低值易耗品为周转材料 1411）。存货、主营业务收入（销售出库 / 退货按物料分类分摊不含税金额）、主营业务成本按物料分类，其他入库 / 其他出库的对方科目按收发类别（维度 `IN_CATEGORY` / `OUT_CATEGORY`）可以分别设置；用途可声明后备用途（`AccountRole.fallback()`），没有任何设置时沿用后备用途的科目（其他出入库对方科目 → 待处理财产损溢）；设置的科目必须是启用的末级科目，被设置引用的科目视为已使用（不能删除、不能增加下级）。新增自动凭证的用途时在 `AccountRole` 中登记。另有科目范围用途（`AccountRole.scope()`：库存现金 `CASH` 1001、银行存款 `BANK` 1002），设置的科目及其全部下级都属于该用途，可以是上级科目（不妨碍增加下级）：结算账户校验、银行对账、出纳日记账、现金流量表、资金计划按 `FinAccountService.cashCodes()` / `roleCode()` 识别，前端 `AccountSelect` 用 `:roles="['CASH', 'BANK']"` 限定可选科目（`GET /fin/account/scopes`）；现金流量表识别进项、销项税额也取 `roleCode(INPUT_VAT / OUTPUT_VAT)`。Java 代码中不写科目编码，只有报表格式（资产负债表、利润表模板，现金流量表按一级科目归类）按企业会计准则编码前缀定义。

权限：`fin:voucher:list/add/edit/remove/audit/post/reverse`、`fin:book:list`（科目余额表、明细账、辅助核算）、`fin:report:list`、`fin:{ar,ap}:list/add/remove/voucher/baddebt`、`fin:netting:add/remove`（应收应付对冲）、`fin:{receipt,payment}:list/add/remove/voucher/confirm`、`fin:advance:list/add`、`fin:invoice:list/edit`、`fin:statement:list/add/edit/remove`（供应商对账）、`fin:partnerStatement:list`、`fin:offset:list/add/edit/remove/review`、`fin:cashier:list`、`fin:claim:list/add/pay`、`fin:loan:list/add/pay`、`fin:bank:list/edit`、`fin:transfer:list/edit`、`fin:fundPlan:list/edit`、`fin:io:list/add/edit/remove/confirm/category`、`fin:asset:list/add/edit/remove/depreciate/move`、`fin:assetCheck:list/add/edit/remove`、`fin:consumable:list/add/confirm/remove`、`fin:cost:list/run`、`fin:budget:list/edit`、`fin:analysis:list`、`fin:period:list/close/tax`（增值税结转）、`fin:account:list/add/edit/remove`、`fin:opening:list/edit`、币种汇率与期末调汇 `fin:currency:list/edit`、凭证科目设置 `fin:accountRule:list/edit`。

## 智能（AI）

代码在 `modules/ai`（Gradle 模块 `lemon-modules/lemon-ai`，**只依赖 lemon-framework**），业务模块向 AI 提供能力的契约在 `framework/ai`；前端 `views/ai`、`api/ai`、`utils/sse.js`（POST + SSE 读取）、`utils/markdown.js`（marked + DOMPurify）。顶部模块「智能」（`/ai`，菜单 ID 16）：AI 问数（`ai:chat:use`）、智能录入、数据整理、智能报告、AI 设置（`ai:config:list` / `ai:config:edit`）。

只接国产大模型：DeepSeek、通义千问（阿里云百炼兼容模式）、智谱 GLM、Kimi、豆包（火山方舟），以及其他兼容 OpenAI 协议的服务（私有化部署等，服务商选「其他」）。它们都兼容 **OpenAI Chat Completions 协议**，项目没有引入任何官方 SDK，由 `OpenAiCompatibleClient`（JDK HttpClient + Jackson）实现用到的部分。

### 架构

```
framework/ai                     业务模块向 AI 提供能力的契约（不依赖 ai 模块）
├── AiTool                       AI 问数可调用的查询（函数调用）
├── AiExtractTarget / AiPrefill  智能录入的目标单据与预填结果
├── AiCleanseSource / AiCleanseRecord / AiCleanseChange / AiCleanseField   数据整理的主数据来源
├── AiReportSource / AiReportPeriod                                         智能报告的数据来源
├── AiSchema / AiToolArgs / AiToolResult                                    JSON Schema 构造、工具参数、工具结果（行数上限）
└── AiTextGenerator / AiTextRequest                                         业务模块调用模型生成文本（方向相反：业务调用 AI）

modules/ai
├── client     LlmClient 接口 + OpenAiCompatibleClient；LlmRequest / LlmMessage / LlmResponse / LlmUsage 等；JsonSchemaValidator
├── registry   AiToolRegistry、AiExtractRegistry、AiCleanseRegistry、AiReportRegistry：收集契约 Bean，检查标识，按当前用户权限过滤
├── service    AiModelService（业务功能调用模型的入口）、AiConfigService（AI 设置）、AiUsageService（用量与上限）、
│              AiChatService / AiChatStreamService（AI 问数的会话与流式回答）、AiPrompts（系统提示）、AiAsyncContext
└── controller / entity / mapper / dto / model（AiProvider、AiFeature、AiMessageRole）
```

**调用模型统一经过 `AiModelService`**：读取当前租户的「AI 设置」，检查已配置、已启用、该功能的开关已打开、本月用量未超上限；请求中带图片时用识图模型（未配置时提示），否则用对话模型；成功或失败（已有消耗时）都记录用量。方法：`chat`（普通对话 / 带工具的对话，返回 `toolCalls`）、`stream`（流式，逐段回调文字，内部累积流式的 tool_calls 增量）、`chatJson`（`response_format = json_object`，提示词中给出 schema，返回后按 schema 校验，不通过时把错误告诉模型重试一次）、`endpoint` / `requireAvailable`。图片用 `LlmMessage.user(文字, List<LlmImage>)`，按 OpenAI 协议以 base64 data URL 放在 `image_url` 中。

`OpenAiCompatibleClient` 的约定：连接超时 `lemon.ai.connect-timeout`（10 秒），等待响应 `lemon.ai.read-timeout`（120 秒）；429（额度不足的 429 除外）、5xx、连接失败按指数退避重试（`lemon.ai.max-retries` 默认 2 次，`retry-backoff` 1 秒起翻倍，参考 `Retry-After`），流式请求只在收到数据前重试；错误分类为 `LlmException`（`BizException`）并给出可读提示：API Key 无效、余额或额度不足、限流、模型不存在、接口地址不正确、超时、无法连接等（消息键 `ai.error.*`）；服务商没有返回用量时按字符数估算（`LlmUsage.estimated`）。**不要在数据库事务中调用模型**。

### AI 设置（按租户）

表 `ai_config`（每个租户一条，`uk_ai_config (tenant_id)`）：服务商（`AiProvider`，内置默认接口地址，模型名称不写死在代码里，页面按服务商给出常见示例作占位提示）、接口地址（为空用默认地址，粘贴了完整的 `/chat/completions` 地址会自动去掉）、API Key（**只写不读**：查询只返回 `apiKeySet` 和脱敏的 `apiKeyMask`，保存时为空表示不修改，实体字段 `WRITE_ONLY`，操作日志的 `OperLogAspect` 也隐藏 `apiKey`；库中由 `AiKeyCipher` 用 AES-256-GCM 加密保存为 `enc:` 开头的密文，密钥取 `lemon.ai.secret-key`（环境变量 `LEMON_AI_SECRET_KEY`），为空时取 `lemon.jwt.secret`，更换后已保存的 Key 无法解密、视为未配置，需要重新填写；升级前的明文 Key 由 `AiConfigService.find()` 读取时改写为密文）、对话模型、识图模型（为空时智能录入只支持 PDF / Excel / 文本）、总开关、每月 token 上限（为空不限）、五个功能开关（问数、录入、整理、报告、AI 写作，默认关闭）、温度、单次最大输出 token。

页面「AI 设置」顶部醒目提示「业务数据会发送给所配置的第三方模型服务」，打开总开关或任一功能时再弹出确认；「测试连接」用表单中的配置（API Key 留空时用已保存的）发一个极短的请求，显示模型回复、耗时、用量或失败原因；右侧显示本月用量（合计 / 上限、按功能、按人员）。

接口：`GET/PUT /ai/config`、`GET /ai/config/providers`、`POST /ai/config/test`、`GET /ai/config/usage`；`GET /ai/config/status`（登录即可，返回各功能是否可用，不含配置内容，业务页面据此显示引导）。

用量表 `ai_usage`（用户、功能 `AiFeature`：CHAT / EXTRACT / CLEANSE / REPORT / WRITE / TEST、模型、输入 / 输出 token、时间），每次调用一条；调用前按本月合计检查上限。

### AI 问数

表 `ai_conversation`（用户、标题、时间）、`ai_message`（会话、角色 USER / ASSISTANT / TOOL、文字、工具调用 ID / 名称、`tool_calls`、`tool_result`、token）。**只能访问自己的会话**（按 `user_id` 过滤，别人的会话视为不存在，管理员也一样）；消息历史接口不返回 `tool_calls` / `tool_result` 大字段，工具结果用 `GET /ai/chat/messages/{id}/data` 按需读取。

接口：`GET/POST /ai/chat/conversations`、`PUT/DELETE /ai/chat/conversations/{id}`、`GET /ai/chat/conversations/{id}/messages`、`GET /ai/chat/messages/{id}/data`、`POST /ai/chat/conversations/{id}/send`（返回 `text/event-stream`；会话不存在、AI 不可用、超过上限时直接返回普通 JSON 错误）。

`AiChatStreamService`：在请求线程中校验并保存提问，之后在独立线程池（`lemon.ai.stream-threads`）中进行「模型 → 工具 → 模型」循环。异步线程通过 `AiAsyncContext` 带上**租户、登录用户（SecurityContext）、语言**，所以工具在提问人的权限和数据权限下执行、提示按用户语言生成；SSE 结束时的 ASYNC 分派在 `SecurityConfig` 中放行（原请求已鉴权）。事件：

| 事件 | 数据 | 说明 |
| --- | --- | --- |
| `status` | `{text, tool}` | 如「正在查询：销售订单汇总」 |
| `delta` | `{text}` | 回答文字的增量 |
| `data` | `{messageId, tool, label, arguments, data, total, truncated, error}` | 工具返回的数据，前端显示为表格 |
| `done` | `{messageId, usage: {promptTokens, completionTokens, estimated}, cancelled}` | 结束 |
| `error` | `{message}` | 失败原因（可读提示） |

工具循环：只把当前用户有权限的 `AiTool` 提供给模型；模型请求调用时再次检查权限、按 JSON Schema 校验参数，一轮中的多个调用依次执行后一次性回传；参数错误、业务异常、没有权限都作为工具结果回传给模型（不中断对话）；最多 `lemon.ai.max-tool-rounds`（6）轮，最后一轮不再提供工具、要求直接回答。系统提示（`ai.prompt.chatSystem`）说明身份、只能基于工具结果回答、不知道就说不知道、不编造数字、金额带单位、今天日期与当前公司 / 用户、按用户语言回答；只带最近 `lemon.ai.history-messages`（20）条历史，并去掉没有完整工具结果的工具调用。前端停止生成时中止请求，服务端检测到连接断开后停止读取，已生成的部分照常保存。

页面「AI 问数」：左侧会话列表（新建、重命名、删除），右侧对话；回答用 Markdown 渲染（`utils/markdown.js`，marked 解析后经 DOMPurify 清理，禁止图片、样式和表单），查询过程可折叠，工具数据以表格显示；Enter 发送、Shift + Enter 换行、停止生成；未配置或未开启时引导到「AI 设置」。

### 为业务模块添加 AI 能力

在业务模块中实现 `framework/ai` 的契约并注册为 Spring Bean（放在本模块的 `ai` 包下），AI 模块启动时收集，标识格式不对或重复时启动失败。说明文字一律写消息键（本模块资源包，给模型看的提示词也要中英文），参数说明用 `AiSchema` 在每次调用时构造。

| 契约 | 要点 |
| --- | --- |
| `AiTool` | `name()`（小写字母、数字、下划线，全局唯一）、`labelKey()`（「正在查询：xxx」的名称）、`descriptionKey()`（给模型看的说明）、`parameters()`（JSON Schema）、`permission()`（hasPerm 语义，没有权限的用户看不到）、`execute(AiToolArgs)`。只查询、调用本模块 Service（数据权限自动生效）；返回 record / List，或 `AiToolResult.rows(行, 总数)`；列表最多 `AiTool.MAX_ROWS`（200）行，超出由 AI 模块截断并告诉模型；不返回密码、证件号、密钥等敏感字段 |
| `AiExtractTarget` | `key()`（`模块.名称`，如 `scm.purchase-order`）、`labelKey()`、`permission()`（一般是单据的新增权限）、`schema()`（模型输出的结构，只描述单据上能看到的信息）、`instructionKey()`（可选补充说明）、`prefill(抽取结果)`（只查询：名称匹配成 ID，匹配不上保留原文并返回 `AiPrefill.Warning`）、`route()` / `form()`（前端打开的页面和表单标识，用户核对后自己保存） |
| `AiCleanseSource` | `key()`、`labelKey()`、`viewPermission()` / `applyPermission()`（查看与应用分开）、`editableFields()`、`page(页码, 条数, 关键字)`（返回 `AiCleanseRecord`：ID、编码、名称、规格、分类、单位、少量其他字段）、`apply(AiCleanseChange)`（调用本模块 Service 的修改方法，与手工修改相同的校验和变更历史）。`AiCleanseRegistry.apply` 会先检查应用权限和可修改字段。可选：`get(id)`（当前值，采纳前检查建议是否过期）、`categoryOptions()`（分类的取值 → 名称）、`supportsDisable()` / `disable(id)`（疑似重复的记录停用）；公共方法在 `AiCleanseSupport`（按实体注解校验、构造 extra），见下文「数据整理」 |
| `AiReportSource` | `key()`、`labelKey()`、`permission()`、`requiresAllData()`（汇总全公司数据、底层查询不按数据权限过滤的来源返回 true，没有「全部数据」权限的用户不提供）、`order()`（报告中板块的顺序）、`snapshot(AiReportPeriod)`：返回期间内的指标快照 record（汇总值和少量排行，金额单位元），环比 / 同比用 `period.previous()` 自己查询放进快照，增长率、占比用 `AiReportMetrics` 算好（模型不做计算） |

示例实现见测试 `lemon-admin/src/test/.../modules/ai/AiDemoContracts.java`。

#### 业务模块调用模型生成文本

上面的契约都是「AI 调用业务」；业务模块需要模型生成文本（客服回复草拟、翻译、评价回复、刊登标题 / 描述优化等）时注入 `framework/ai/AiTextGenerator`：`isAvailable()`（已配置、已启用、「AI 写作」开关已打开）、`unavailableReason()`（按当前语言的原因，页面提示用）、`generate(AiTextRequest)`（系统提示、用户内容、可选输出语言、最大 token、温度，返回去掉首尾空白的文本；不可用、超过月度上限、调用失败抛 `BizException`）。由 ai 模块的 `AiTextService` 实现：经 `AiModelService.chat(AiFeature.WRITE, ...)`，指定语言时在系统提示末尾追加 `ai.prompt.writeLanguage`，用户内容超过 2 万字符截断，用量记在「AI 写作」下。功能开关为 `ai_config.write_enabled`（AI 设置页的「AI 写作」，默认关闭）。业务模块用 `ObjectProvider<AiTextGenerator>` 注入（没有 ai 模块时按不可用处理），不要在事务中调用，提示词写消息键，业务数据只放需要的字段（不放电话、地址等敏感信息）。电商的使用见「跨境电商 → 客服与评价」中的 AI 草拟与翻译。

#### 问数工具

代码在各模块的 `ai` 包（`wms/ai/WmsStockAiTools`、`scm/ai/ScmOrderAiTools`、`scm/ai/ScmSupplierAiTools`、`fin/ai/*`、`ecom/ai/EcomSalesTool`、`EcomReplenishTool`；成对的工具写成一个类中的嵌套 `@Component`，如 `FinAgingTools.Receivable / Payable`），消息键 `<模块>.ai.tool.*`（名称与 `.desc` 说明）、`<模块>.ai.param.*`（参数说明）。公共部分在 `wms/ai/AiQuerySupport`（供应链、电商依赖仓库模块，可直接使用）：通用参数 `startDate` / `endDate` / `limit`（默认 50，最大 200）的 Schema 与取值、日期范围的默认值与校验（跨度不超过一年）、`pick`（模型给出的编码或名称匹配基础资料：完全一致优先，唯一的包含匹配次之，没有或有多个时抛出 BizException 列出候选，模型据此请用户确认）、`fetch`（分页读完再在 Java 中排序）、`plain`（去掉数量末尾的 0）。`WmsAiLookup`（仓库、物料）、`ScmAiLookup`（客户、供应商）按文字匹配 ID；财务的 `FinAiSupport` 放通用参数（`startDate` / `endDate` 默认本月 1 日至今天，`period` 为 yyyyMM，`top` 行数），财务汇总结果**第一行是「合计」**（`AiToolResult.rows(行, 总数)`，总数含合计行），报表类结构化结果用 `AiToolResult.of`。金额单位元，比率为百分数（字段名带 `Percent`）。

| 工具 | 权限 | 数据来源 | 说明 |
| --- | --- | --- | --- |
| `wms_stock` | `wms:stock:list` | `WmsStockQueryService.summaryPage / stockPage` | 按物料汇总（可用 = 库存 - 冻结，是否低于安全库存）；`detail` 按仓库、库位、批次；`lowStockOnly` 低于安全库存 |
| `wms_expiring_batches` | `wms:trace:list` | `batchPage` | 指定天数内到期（含已过期）的在库批次，`daysLeft` |
| `wms_stock_age` | `wms:stock:list` | `batchPage` | 批次库龄（首次入库日期起），区间 0-30 / 31-90 / 91-180 / 181-365 / 365+；只含批次管理的物料 |
| `wms_in_out_summary` | `wms:inout:list` | `inOutPage` | 收发存，默认本月 |
| `wms_stock_flow` | `wms:flow:list` | `flowPage` | 出入库流水，默认最近 30 天 |
| `scm_purchase_orders` / `scm_sales_orders` | `scm:purchase:list` / `scm:sales:list` | `ScmOrderService.page` | 订单清单（数据权限）；销售订单只有直接开单和平台订单出库生成的隐式订单，页面没有菜单、内置角色不授予该权限 |
| `scm_purchase_summary` / `scm_sales_summary` | 同上 | `ScmOrderStatsService`（`ScmOrderStatsMapper.xml`） | 已审核及以后的订单明细按供应商 / 客户、业务员、物料、月份汇总，本位币金额排名、占比，末行合计（数据权限） |
| `scm_backorders` | `scm:purchase:list`（客户欠交另需 `scm:sales:list`） | `ScmPlanningService.backorders` | 采购未到货，逾期天数（欠交清单没有单独的页面和菜单，按订单查看权限提供） |
| `scm_purchase_in_docs` / `scm_sales_out_docs` | `scm:purchaseIn:list` / `scm:salesOut:list` | `ScmTradeDocService.page` | 入库单 / 出库单与退货单（查退货时另需退货单的查看权限），末行合计 |
| `scm_purchase_price_history` | `scm:purchase:list` | `ScmSupplierPriceService.history` | 采购入库成交价 |
| `scm_supplier_performance` | `scm:supplier:list` | `ScmSupplierService.kpi` | 供应商绩效（订单数、入库金额、准时交货率、退货率），可排行 |
| `ecom_sales_profit` | `ecom:report:list` | `EcomReportService.byStore / bySku / byCountry` | 平台订单的销售额、平台费用、退款、商品成本、物流成本、广告花费与利润按店铺 / SKU / 国家汇总（本位币，`EcomSalesTool`） |
| `ecom_replenish_suggestions` | `ecom:replenish:list` | `EcomReplenishService.rows` / `purchaseRows` | 补货建议：`stage` = PLATFORM（默认）平台仓补货（7 / 14 / 30 / 60 天销量、加权日均、平台仓库存与头程在途、可售天数、建议补货量、紧急程度），PURCHASE 本地仓采购（日均、平台仓建议合计、本地仓库存、采购在途、采购周期、建议采购量、默认供应商）（`EcomReplenishTool`） |
| `fin_receivable_aging` / `fin_payable_aging` | `fin:ar:list` / `fin:ap:list` | `FinBillService.aging` | 按客户 / 供应商的余额、未到期、逾期合计与 1-30 / 31-60 / 61-90 / 90+ 天；`asOf`、`keyword`、`overdueOnly`（按逾期额排序） |
| `fin_receipt_summary` / `fin_payment_summary` | `fin:receipt:list` / `fin:payment:list` | `FinSettlementService.partnerSummary`（`selectPartnerSummary`） | 期间内已生效的收付款按往来单位汇总 |
| `fin_financial_statement` | `fin:report:list` | `FinFinancialStatementService.incomeStatement / balanceSheet` | `report` = INCOME / BALANCE；每行「项目 + 报表各列」，最后是指标（毛利率、净利率、资产负债率、流动比率等） |
| `fin_gross_margin` | `fin:analysis:list` | `FinAnalysisService.grossMargin` | 按物料 / 客户 / 月份，可按收入、毛利、毛利率排序 |
| `fin_fund_balance` | `fin:cashier:list` | `FinCashierService.daily` | 各现金、银行账户的期初、收入、支出、期末 |
| `fin_budget_execution` | `fin:budget:list` | `FinBudgetService.execution` | 全年与截至本月的累计预算、执行数、执行率 |
| `fin_expense_claim_summary` | `fin:claim:list` | `FinClaimService.summary` | 已审批、已付款的报销按部门或费用科目汇总，不含报销人 |

约定：结果为精简的 record（编码、名称、数量、金额、日期、状态），状态 / 类型返回枚举名称并在说明中写明含义；金额字段 `amount` 在说明中注明是订单币种还是本位币；列表用 `AiToolResult.rows(行, 总数)`，需要合计的汇总在最后一行（财务为第一行）放「合计」。新增的查询都写在 XML 中（`FinSettlementMapper.selectPartnerSummary`、`FinExpenseClaimMapper.selectSummary` 等）。测试 `AiQueryToolTests`：仓库、供应链的每个工具直接调用验证结果，`MockLlmServer` 模拟模型依次调用订单查询与汇总，验证只提供有权限的工具、本部门数据权限生效、无权限的调用被拒绝；`AiToolsBTests`：财务工具（含各参数分支）直接调用，检查结果中没有敏感字段，应收账龄与回款汇总按部门数据权限过滤、无权限时不提供与拒绝调用。

### 智能录入

上传单据图片 / PDF / Excel 或粘贴文字，AI 识别成结构化数据，打开对应业务页面的**新增表单并预填**，用户核对后由原表单保存（走原有的权限、数据权限和校验）。**AI 不保存任何单据**，也不保存上传的文件。页面「智能录入」（菜单 362，`ai:extract:use`，内置给总经理、采购员、会计）；接口另外要求目标自身的权限（一般是单据的新增权限），没有时目标不出现在列表中、调用返回 403。

| 目标（`AiExtractTarget`） | 类 | 权限 | 预填 |
| --- | --- | --- | --- |
| `scm.purchase-order` | `scm/ai/ScmPurchaseOrderExtractTarget`（公共部分 `ScmExtractSupport`；`scm.sales-order` / `ScmSalesOrderExtractTarget` 仍在代码中，需要 `scm:sales:add`，销售订单页面没有菜单、内置角色不授予） | `scm:purchase:add` | 供应商（税号 → 编码 / 名称精确 → 名称模糊 → 去掉「（地区）有限公司」等后缀再模糊）、仓库、物料（编码 → 名称 + 规格 → 模糊）、币种（外币须有汇率）；单据单位是物料的辅助单位时换算为基本单位并带上 `unitName` / `unitRatio`，不是时提示；单价为含税单价，没有单价时按金额 ÷ 数量；金额与数量 × 单价、合计与明细之和不一致时提示；对方单号写入备注 |
| `scm.supplier` / `scm.customer` | `ScmSupplierExtractTarget`、`ScmCustomerExtractTarget` | `scm:supplier:add` / `scm:customer:add` | 名片、营业执照、开票信息；已有相同税号或名称时提示可能重复；邮箱格式检查（客户没有邮箱字段，写入备注） |
| `wms.material` | `wms/ai/WmsMaterialExtractTarget` | `wms:material:add` | 分类以可选用分类的完整路径作为枚举给模型，按编码、完整路径或不重名的名称匹配（`MaterialCategoryTree.resolve`）；编码已被使用、名称和规格相同的物料已存在时提示 |
| `fin.expense-claim` | `fin/ai/FinExpenseClaimExtractTarget` | `fin:claim:add` | 发票、车票等每张票据一行；费用科目只能从启用的末级费用科目（5101 / 6601 / 6602 / 6603 下，与报销页面一致）中选，科目列表作为枚举给模型；金额为价税合计；发票号码、销售方写入明细说明 |

**后端**（`modules/ai`）：`AiExtractController`（`GET /ai/extract/targets`、`POST /ai/extract/detect`、`POST /ai/extract`，multipart：`target`、`text`、`files`）→ `AiExtractService` → `AiDocumentReader` 读取输入 → `AiModelService.chatJson`（功能 EXTRACT：开关、月度上限、用量；带图片时用识图模型，未配置时提示）→ 目标的 `prefill`，返回 `{target, label, route, form, data, warnings, extracted, source, truncated, promptTokens, completionTokens}`。提示词 `ai.prompt.extractSystem`（只提取看得到的信息、看不清填 null、数字不带单位、日期格式、名称照抄、明细逐行）+ 目标的 `instructionKey`，schema 由 `chatJson` 放进系统提示并校验（不通过重试一次）。不选目标时 `detect` 把当前用户可用的目标列表（标识 + 名称）和内容前 3000 字交给模型，返回最多 3 个候选（可能性、依据），由用户确认后再识别；只有一个可用目标时不调用模型。

`AiDocumentReader`：图片按文件头识别 jpg / png / webp（最多 5 张、每张 5MB）；PDF 用 openpdf 提取文字（10MB、前 20 页），**扫描件提取不到文字时提示截图后以图片上传**——服务端不渲染 PDF 页面：openpdf 不支持渲染，引入 PDFBox 等渲染库体积和内存开销较大，而截图上传的效果相同；txt / csv 按 UTF-8 解码，不合法时按 GB18030；Excel 由前端用 exceljs 解析成制表符分隔的文字后作为文本提交（最多 3 个工作表、每个 300 行）；文字合计超过 20000 字时截断并提示。全部在内存中处理，请求结束即丢弃。

`framework/ai/AiPrefillBuilder`：业务模块写 `prefill` 的辅助类——读取模型输出（容忍「1,200 元」这类字符串数字、2026年1月5日这类日期）、`match`（精确 → 模糊 → 去后缀再模糊，唯一的模糊结果采用并提示确认，多个或没有时不填 ID、保留原文并提示）、`qty` / `price` / `total` / `taxRate`（0.13 换算为 13）/ `date`（距今超过一年提示）检查，提示文字在 framework 资源包 `framework.ai.warn.*`。提示的 `field` 是表单字段路径（`partnerId`、`items[2].materialId`），前端据此高亮。

**前端**：`views/ai/extract/index.vue`（选择目标或自动识别、拖拽 / 粘贴截图 / 粘贴文字、识别进度、结果预览、「生成表单」）；`components/ai/` 下 `AiExtractInput`（输入）、`AiExtractPreview`（字段与提示）、`AiExtractProgress`、`AiExtractButton`（业务页面工具栏的「AI 识别」，有 `ai:extract:use`、目标的新增权限且租户开启了智能录入时显示，在当前页面识别后直接打开表单）、`AiPrefillAlert`（表单顶部的提示列表，有提示的字段加 `ai-warn` 黄色边框）；`composables/useAiPrefill.js`：「生成表单」时识别结果**只保存在内存中**（不写 sessionStorage / localStorage，刷新即丢弃，10 分钟内有效、只用一次），跳转到 `route?ai=form`，业务页面挂载时取出并打开新增表单。业务页面接入只需几行：

```js
const ai = useAiPrefill('supplier', (data) => drawer.openCreate(data), () => drawer.open.value)
// <AiExtractButton target="scm.supplier" perm="scm:supplier:add" @result="ai.apply" />
// <AiPrefillAlert :ai="ai" />，<a-form-item :class="ai.cls('name')">
```

已接入：采购订单（`components/scm/OrderPage.vue`、`OrderForm.vue`：匹配不上的往来单位、物料在选择框下显示识别出的原文）、供应商、客户、物料、费用报销。新增目标时：业务模块实现 `AiExtractTarget`（用 `AiPrefillBuilder`），`data` 的字段与前端新增表单一致，页面按上面接入；`ai.extract.field.*` 补充预览用的字段名称。测试 `AiExtractTests`（各目标的预填、图片走识图模型、PDF 文字提取与扫描件提示、自动判断、目标权限、功能关闭、用量）与 `AiPrefillBuilderTests`（纯计算）。

### 数据整理

页面「数据整理」（菜单 363，`ai:cleanse:list`；采纳 / 忽略按钮 3630，`ai:cleanse:apply`；内置给采购员、仓库管理员）：选择数据类型（可加编码或名称关键字限定范围）发起整理任务，后台执行并显示进度，结果分「疑似重复」「规范化建议」两个标签页（原值 → 建议值、理由、置信度，按状态 / 字段 / 置信度 / 记录筛选），逐条或批量采纳、忽略。**AI 只生成建议，采纳前不修改任何数据**；采纳调用业务模块的 Service（与手工修改相同的校验、变更历史），疑似重复**只建议停用、不自动合并**（合并涉及大量业务引用；确认重复的客户 / 供应商可在资料列表中用「合并到…」合并，见「供应链管理 → 资料合并」）。

| 数据类型（`AiCleanseSource`） | 类 | 查看 / 应用权限 | 可修改字段 | 发给模型的字段 |
| --- | --- | --- | --- | --- |
| `wms.material` | `wms/ai/WmsMaterialCleanseSource` | `wms:material:list` / `wms:material:edit` | 名称、规格、分类（物料分类，候选为编码 → 完整路径，按当前租户可选用的分类校验）、计量单位 | 编码、名称、规格、分类、单位、条码（启用的物料，不含多规格的 SKU） |
| `scm.customer` / `scm.supplier` | `scm/ai/ScmCustomerCleanseSource`、`ScmSupplierCleanseSource` | `scm:customer:list` / `edit`，`scm:supplier:list` / `edit` | 名称、联系人、地址 | 编码、名称、联系人、地址、税号（只用于查重；不含电话、邮箱、银行账号、信用额度） |

采纳时来源先按实体注解校验（`AiCleanseSupport.validate`，业务 Service 的修改方法本身不做 Bean Validation），不允许改成与其他启用记录重名（物料为名称 + 规格，`WmsMaterialService.existsSameNameSpec`；客户 / 供应商为名称，`existsEnabledName`），再调用 `update`；停用调用 `changeStatus`。业务模块为此新增的只读查询：`pageForCleanse`（启用的记录、按 ID 升序、只查需要的列）。`DictLookup` 新增 `options(字典)`（值 → 名称）。

**执行过程**（`AiCleanseRunner`，独立线程池 `lemon.ai.cleanse-threads`，通过 `AiAsyncContext` 带上发起人的租户、登录用户和语言，模型调用不在事务中）：

1. 读取候选记录（`source.page`，每页 500 条，最多 `lemon.ai.cleanse-max-records` 2000 条，超出时任务标记 `truncated`，页面提示按关键字分批整理）。
2. **疑似重复先由程序分组**（`AiDuplicateFinder`，纯计算，单元测试 `AiDuplicateFinderTest`）：NFKC（全角转半角）、小写、乘号（× * ✕）统一为 x、常见单位中文转英文（毫米 → mm）、去掉空格括号等符号、去掉公司后缀（有限公司、Co., Ltd.）；名称和规格拆成词排序（名称 / 规格的拆分和词序不同也相同）。规范化后相同的、税号相同的归为一组；其余要求其中的数字完全相同（M6x20 与 M6x25 不是候选），去掉数字后字符二元组 Dice 相似度 ≥ 0.8 的归为一组（倒排索引只比较有共同二元组的记录，过于常见的二元组不用于比较）；每组最多 20 条，最多 `cleanse-max-groups` 100 组。每次 `cleanse-groups-per-call` 10 组交给模型（`ai.prompt.cleanseDuplicate`）判断是否真的重复、保留哪条、理由、置信度。
3. **规范化建议**：记录按规范化后的名称排序（相近的在同一批），每批 `cleanse-batch-size` 40 条交给模型（`ai.prompt.cleanseNormalize`，附分类的可选值和常用计量单位的出现次数），返回 `{suggestions: [{id, field, value, reason, confidence}]}`。可修改的分类、单位、联系人、地址为空且模型没有给出建议的，生成「缺失字段」提示（只能忽略，到资料页面补充）。
4. 模型输出先按 JSON Schema 校验（`chatJson`，不通过重试一次），再逐条校验：记录在本批 / 本组中、字段可修改、值非空且不超过列宽、与原值不同、分类必须是可选值（给出名称时换成取值）、同一记录同一字段只取一条，不合格的丢弃并计入 `discardedCount`。某一步输出始终不合格时跳过该步（`failedSteps`）；额度、连接等错误任务失败（原因以消息键 + 参数保存，按查看人的语言显示），已生成的建议保留。每步之前检查任务是否已取消，取消后不再保存建议。

**任务**：表 `ai_cleanse_task`（数据类型、关键字、状态 `AiCleanseTaskStatus`、阶段 `AiCleansePhase`、进度与各类计数、token、失败原因、发起人）。**同一数据类型同一时间只能有一个进行中的任务**：进行中时 `running_key` = 数据类型，唯一约束 `(running_key, tenant_id)`，结束时清空；超过 `cleanse-stale-after`（30 分钟）没有进展且不在本实例执行的任务（服务重启等）在下次发起时自动结束。建议表 `ai_cleanse_suggestion`（种类 `AiCleanseKind`：DUPLICATE / NORMALIZE / MISSING；疑似重复每条待停用的记录一行，同组共用组号并记录建议保留的记录；规范化每个字段一行；原值、建议值、理由、置信度 0～100、状态 `AiSuggestionStatus`、处理人和时间）。

**采纳**：每条建议一个事务（`TransactionTemplate`），一条失败不影响其他，逐条返回结果和失败原因；检查数据类型的应用权限（`AiCleanseRegistry.canApply`）、建议待处理；规范化建议先比较记录的当前值与生成建议时的原值，**记录已被修改的建议过期**、不再采纳；成功后按原状态更新为已采纳（并发采纳只有一个成功）。忽略只改变建议状态，同样需要应用权限。

接口（`AiCleanseController`，`ai:cleanse:list` + 数据类型的查看权限，看不到的数据类型的任务视为不存在）：`GET /ai/cleanse/sources`、`GET/POST /ai/cleanse/tasks`、`GET /ai/cleanse/tasks/{id}`（任务与按种类、状态的建议数）、`POST /ai/cleanse/tasks/{id}/cancel`、`GET /ai/cleanse/tasks/{id}/suggestions`（`kinds`、`status`、`field`、`minConfidence`、`keyword`）、`POST /ai/cleanse/suggestions/apply` / `ignore`（`ai:cleanse:apply`，操作日志）。用量记在功能 CLEANSE 下。

**导入字段对应助手**：Excel 导入（`ImportModal`）上传的表头与模板不一致（有模板中没有的列、且有模板字段找不到对应列）时，显示「AI 对应字段」（**归属「数据整理」功能**：该功能开启时显示，用量记在 CLEANSE 下；开关归属整理而不是录入，因为导入的主要是物料、客户、供应商等主数据，与整理同属主数据质量，且不涉及识图）。`POST /ai/import/mapping`（`AiImportController`，登录即可调用，导入本身仍由各业务接口校验权限）：请求为模板字段、表头和前几行样例（每格最多 50 字、最多 3 行发给模型），表头（去掉表示必填的「*」）与模板名称规范化后相同的直接对应，全部对应上时不调用模型；模型返回的对应逐条校验（表头存在、字段存在、每个字段 / 每列只对应一次）。返回 `{mappings: [{header, key, reason}], unmatched, missing}`；前端 `components/ai/AiImportMapper.vue` 显示对应关系供用户调整（不导入、必填字段缺失、重复对应时提示），应用后 `readExcel(file, columns, 字段 → 表头)` 按对应关系重新读取，继续原有的转换与导入流程。

前端：`views/ai/cleanse/index.vue`（左侧任务列表；发起；进度条、阶段与计数，进行中每 2 秒刷新；取消）、`SuggestionTable.vue`（两个标签页共用：疑似重复按组显示，采纳即停用；规范化显示原值 → 建议值，分类显示名称）；`api/ai/cleanse.js`；`utils/excel.js` 的 `readExcelHeaders`。测试 `AiCleanseTests`（`MockLlmServer`）：任务执行流程与发给模型的数据范围、建议的校验与丢弃计数、缺失字段提示、采纳后业务数据确实修改、业务校验失败（同名同规格）时提示且不影响同批其他建议、记录被修改后建议过期、停用重复记录、忽略、已处理 / 缺失提示不能采纳、权限（无 `ai:cleanse:apply`、无业务修改权限、看不到数据类型）、并发任务限制与取消、模型失败时任务失败、功能关闭、导入字段对应。

### 智能报告

页面「智能报告」（菜单 364，`ai:report:list`；生成按钮 3640，`ai:report:generate`；内置给总经理）：按周（周一至周日）/ 按月汇总当前用户有权限的业务数据，由 AI 撰写 Markdown 经营报告（概览、各板块要点、异常与风险、建议）。**AI 只读数据、撰写文字，不修改任何业务数据。**

**数据来源**（`AiReportSource`，复用各模块已有的统计，快照只含汇总值和前 5 名排行，含本期、上期、去年同期及算好的环比 / 同比）：

| 来源 | 类 | 权限 | 全部数据 | 数据来自 |
| --- | --- | --- | --- | --- |
| `fin.finance` 财务 | `fin/ai/FinFinanceReportSource` | `fin:report:list` | 是 | 利润表趋势 `incomeTrend`（只有整月期间：本月、上月、去年同月的收入、成本、营业利润、净利润）、资金日报 `FinCashierService.daily`（期初、收入、支出、期末）、账龄分析 `FinBillService.aging`（应收 / 应付余额、逾期、90 天以上、余额前 5） |

目前只有财务一个来源；电商、供应链的报告来源可按同样方式实现 `AiReportSource`（复用 `EcomReportService`、进销存报表的汇总）。

**生成**（`AiReportService`）：选择后台生成而不是流式输出——报告较长（几十秒到两分钟），后台生成不占用连接，关闭页面不会中断，与定时生成走同一条路径；页面每几秒轮询状态。请求线程中检查 AI 可用（功能 REPORT 的开关、月度上限）、期间不在未来、同一用户同一期间没有正在生成的，用 `AiReportCollector` 在当前用户的权限、数据权限、语言下收集有权限的来源（`AiReportRegistry` 按权限和 `requiresAllData` 过滤；一个来源失败只在该板块写 `error`），快照 JSON 存入 `ai_report.snapshot` 后返回报告 ID；后台线程池（带上租户、登录用户、语言，`AiAsyncContext`）调用模型（流式读取，避免长回答超过等待时间），完成后保存正文、用量，失败保存可读原因；超过 30 分钟仍在生成中的显示为已中断。提示词（`AiReportPrompts`，`ai.prompt.reportSystem` / `reportData`）给出期间、对比期间、公司、结构和语言，**明确要求所有数字只能来自快照、不得编造或自行计算**（增长率等已在快照中算好，为空表示不适用），`LIMITED` 来源要注明口径。用量记在 REPORT 下。

**定时生成**（`AiReportJobs`：`ai.weeklyReport` 每周一 7:00 生成上周周报，`ai.monthlyReport` 每月 1 日 7:30 生成上月月报；JobHandler 首次启动时自动登记到「定时任务」，按租户逐个执行）：只对「AI 设置」中开启了智能报告的租户生成，已生成过的不重复；没有登录用户，以「全部数据」的系统身份（全部权限、用户 ID 为空）收集全部来源，按默认语言撰写，成功后站内消息（提醒）通知有 `ai:report:list` 权限的用户（没有时发给超级管理员），点击打开 `/ai/report?id=`。

**查看权限**：手动生成的报告按生成人的权限取数，**只有生成人能看**（管理员也一样）；定时生成的报告包含全公司各板块数据（含财务），**只有 `ai:report:list` 且数据权限为「全部数据」的用户能看**，其他人列表中看不到、详情视为不存在。因此「智能报告」菜单只应授给管理层角色（内置只给总经理）；站内消息发给全部有该权限的用户，但消息本身不含数据。删除：本人生成的、或能看到的自动报告（需要 `ai:report:generate`）。

表 `ai_report`（期间类型 `AiReportPeriodType`、期间起止、标题（默认语言）、正文、生成人（自动为空）、来源标识、快照（大字段）、状态 `AiReportStatus`、失败原因、输入 / 输出 token）。接口：`GET /ai/report`（`periodType`，不含正文和快照）、`GET /ai/report/sources`、`GET /ai/report/{id}`（含正文）、`GET /ai/report/{id}/snapshot`、`POST /ai/report`（`{periodType, date}`，期间内任一天）、`DELETE /ai/report/{id}`。

前端：`views/ai/report/index.vue`（列表，周报 / 月报筛选，有生成中的报告时定时刷新）、`GenerateModal.vue`（类型、周 / 月选择，显示将包含的数据来源和按数据权限的来源）、`ReportDetail.vue`（子页：Markdown 渲染 `components/ai/MarkdownView.vue`（`utils/markdown.js` 安全渲染）、复制 Markdown、下载 .md、打印、数据快照）；`api/ai/report.js`。测试 `AiReportTests`（`MockLlmServer`）：来源的快照与已有统计一致（资金日报、账龄、利润表）、按权限和数据权限过滤来源、手动生成（后台撰写、提示词包含快照与禁止编造的要求、列表不返回正文、用量）、没有财务权限的人生成的报告不含财务、模型失败、定时任务以系统身份生成并发站内消息且不重复、自动报告的可见范围、功能关闭时不可用；单元测试 `AiReportMetricsTest`、`AiReportPeriodTypeTest`。

### 数据安全

- AI 功能默认关闭，由管理员在「AI 设置」中配置并逐项开启，页面明确提示数据会发送给第三方模型服务；只向需要的角色分配 AI 菜单（内置：AI 问数给总经理，AI 设置只给超级管理员，租户管理员按套餐获得）。
- 发送给模型的业务数据只来自用户自己有权限、经数据权限过滤的查询结果；工具结果有行数上限，契约要求不返回敏感字段。
- API Key 只写不读，不在日志中出现；SaaS 模式下非平台租户的接口地址不能指向内网 / 本机地址（`lemon.ai.allow-private-network` 可放开，平台租户和单租户部署不受限制，可接入私有化部署的模型）。
- 回答中的 Markdown 经 DOMPurify 清理后才渲染，不渲染图片（避免借图片地址向外发送数据）。
- 每月 token 上限防止费用失控；用量按功能、按人统计。
- 智能报告的快照只含汇总值和少量排行，不含敏感数据；汇总全公司数据的来源要求「全部数据」权限，自动生成的报告只对有「全部数据」权限的用户可见。

### 测试

`AiTests` 用本地 HTTP 服务（`MockLlmServer`）模拟 OpenAI 兼容接口，**不调用任何真实模型**：配置保存与密钥脱敏、测试连接、普通对话、流式对话（SSE 事件顺序）、工具循环（流式 tool_calls 增量 → 执行示例工具 → 回传 → 最终回答）、无权限的工具不提供给模型、轮数上限与结果截断、JSON 输出校验与重试、图片输入的请求格式、用量记录与月度上限、只能访问自己的会话、错误分类与重试（401 / 429 / 额度不足 / 5xx / 模型不存在 / 超时 / 连接失败），以及四个契约的注册表。第二期的功能测试同样用 `MockLlmServer` 按顺序排好模型的响应。

## 平台功能

| 功能 | 说明 | 扩展方式 |
| --- | --- | --- |
| 通知公告 | 「系统管理 → 通知公告」（`sys:notice:list` / `add` / `edit` / `remove` / `publish`，内置授权给超级管理员、租户管理员（随套餐），普通用户只读）：标题、类型（业务字典 `sys_notice_type`，租户可扩展）、正文（Markdown，编辑时可预览；显示用 `components/ai/MarkdownView.vue`，经 `utils/markdown.js` 的 DOMPurify 清理且不显示图片；小程序用 `rich-text`，原始 HTML 按文字显示）、附件（业务类型 `sys_notice`，草稿保存后上传）、发布范围（全员 / 指定部门含下级部门 / 指定角色，`sys_notice_target`）、置顶、有效期（含当天，为空长期有效）。状态 草稿 → 已发布 → 已撤回（`NoticeStatus`，`StatusTransitions` 按原状态更新；撤回后可修改、再次发布，已发布的不能修改、删除）。**发布**时按范围确定接收人写入 `sys_notice_recipient`（启用的用户；之后调动部门、新入职的用户不会自动加入，需要时撤回后再次发布——再次发布按当时的范围增减接收人，已读记录保留），并给接收人发站内消息（类别「公告」`NOTICE`，链接 `/notices?id=`，去重键 `notice:{id}` 每人一条，随站内消息推送到钉钉 / 企业微信 / 飞书；撤回时删除未读的消息，再次发布时补发给新增的接收人和之前没看的人）。列表显示阅读进度（已读 / 应读），详情中查看已读、未读名单。**员工端**（登录即可，`/system/notice/my*`）：工作台「通知公告」卡片（最近 5 条，置顶优先、未读加粗，点击打开详情抽屉）、固定路由「全部公告」`/notices`（不需要菜单权限），只显示发给自己、已发布且未过期的公告；打开详情即标记已读（`PUT /system/notice/my/{id}/read`，对应的站内消息一并已读，演示模式下放行）。未读公告在顶栏铃铛中体现为「公告」类别的未读消息，不另设计数。附件的查看权限为空（`RecordType.viewPerm` 为空表示登录即可，由 loader 判断：有 `sys:notice:list` 的看全部，其他人只能看发给自己的有效公告）。测试 `NoticeTests` | 选择发布范围用 `GET /system/notice/options`（部门树、启用的角色，不需要部门、角色管理的权限）；新租户的公告类型由 `SysDictTenantInitializer` 随业务字典复制 |
| 站内消息 | 顶栏铃铛显示未读数，「我的消息」查看、标记已读。审批任务分配时提醒审批人，流程结束时通知发起人；定时任务发送到期、逾期、预警提醒；发布通知公告时通知接收人（类别「公告」，阅读公告时一并已读） | 业务模块注入 `framework/message/MessageSender`：`send(用户ID, Message)` 或 `sendToPermission(权限标识, Message)`；`Message.dedup(key)` 让同一用户相同的提醒只发一次 |
| 首页待办 | 汇总各模块的待处理事项（待审批、待处理 / 异常 / 逾期未发货的平台订单、在途头程货件、待处理退货退款、待审核的单据草稿、逾期应收、低于安全库存等），按当前用户的权限显示，点击跳转 | 实现 `framework/todo/TodoProvider`，数量在 `XxxTodoMapper.xml` 中一次查询；待办对应列表的部分数据时，链接带上筛选参数（如 `/wms/stock?lowStock=1`、`/ecom/order?localStatus=EXCEPTION`），Web 端页面在 `onMounted` 中、小程序页面在 `onLoad` 中按同名参数筛选 |
| 定时任务 | 「系统监控 → 定时任务」修改 Cron（6 段：秒 分 时 日 月 周）、参数、启停，立即执行，查看执行日志。内置：批次临期、应收逾期、补货提醒、平台订单同步（`ecom.orderSync`，每 30 分钟）、AI 周报 / 月报。`lemon.job.enabled: false` 时只能手动执行（测试环境） | 实现 `framework/job/JobHandler`（key、名称、默认 Cron、run），启动时自动登记 |
| Excel 导出 | 列表页工具栏的导出按钮按当前查询条件、当前显示的列导出（最多 1 万行；列设置中隐藏的列不导出），字典列导出标签 | 页面把 `useTable` 返回的 `exportAll` 传给 `TableToolbar` 的 `exporter`；列定义加 `dict` 导出字典标签，或 `exportValue(record)` 自定义；一列合并显示多项信息时用 `exportColumns: [{ title, dataIndex 或 exportValue, dict }]` 拆成多列导出（如订单的「订单 / 交货日期」导出为订单日期、交货日期两列）。金额、数量导出原始数值（不带货币符号和千分位），往来单位导出为「编码 名称」。采购订单、采购入库 / 退货、销售出库 / 退货、入库单、出库单、调拨单在公共组件 `OrderPage`、`TradeDocPage`、`StockDocPage` 中接入，不需要单独的导出权限（与列表的查看权限相同） |
| Excel 导入 | 物料、客户、供应商、客户执行价、科目期初、存货期初、期初往来，以及电商的在线商品、平台订单、平台结算、广告报告、平台库存报告：下载模板 → 上传 → 逐行校验（与手工新增相同的校验），任何一行出错整批不导入并列出出错的行 | 前端 `ImportModal`（列可配置字典、名称查找、数字、日期、是否）；后端接收 `ImportRequest<T>`，调用 `ImportExecutor.run(req, 新增方法, 校验分组)` |
| 附件 | 采购订单、凭证、发票、供应商对账单、物料、客户 / 供应商资料、通知公告可上传附件（单个文件大小上限见「参数设置」，默认 20MB；禁止可执行文件）。附件存放在 `lemon.upload.attachment-path`，不能直接访问，下载时按业务记录的功能权限和数据权限校验 | 业务模块实现 `framework/record/RecordTypeProvider` 登记业务类型（查看 / 修改权限、数据权限规则、按 ID 读取），前端 `<AttachmentPanel biz-type :biz-id :editable>` |
| 业务参数 | 「系统管理 → 业务参数」按租户设置各模块的业务控制规则（与平台级的「参数设置」不同）。各模块用 `BizRuleProvider` Bean 登记参数（`framework/rule/BizRule`：标识、模块、名称、类型 BOOL / NUMBER / DECIMAL / SELECT / TABLE、默认值、范围；TABLE 是多行多列的数字，值写成 `行;行`、`单元格,单元格`，可为空的列留空表示不限，`BizRuleProvider.validate` 可做行间校验），业务代码通过 `BizRules`（系统模块的 `SysBizRuleService` 实现，修改过的值存 `sys_biz_rule`，按租户缓存 `bizrule:`）读取。已有参数：采购入库超收比例、销售出库超发比例（`scm_order_item.addDone` 按比例放宽）、默认税率（`scm.defaultTaxRate`，见供应链「税率与发票类型」）、客户信用额度控制（审核和出库 / 只在出库 / 不控制）、允许直接开单、进销存单据先存草稿、销售出库明细可选仓库、本公司承担的采购运费计入（存货成本 / 当期费用，`scm.purchaseFreight.cost`）、允许审核自己制单的凭证、收付款先存草稿、冲账单复核人不能是制单人、客户 RFM 分群方式和阈值（`ScmRfmRules`，模块「客户分析」） | 新增业务控制时在本模块的 `*BizRules` 中登记，避免写死在代码里。界面需要按参数显示的开关在 `BizRuleProvider.publicKeys` 中声明为前端可读，登录用户经 `GET /system/biz-rule/values?keys=` 读取（前端 `composables/useBizRules`，未声明的参数不返回） |
| 第三方集成 | 「系统管理 → 第三方集成」按租户接入钉钉、企业微信、飞书的企业自建应用（`sys_im_config`，每个平台一条；应用密钥和机器人加签密钥只写不读，保存时为空表示不修改，操作日志中隐藏）。**登录**：OAuth 授权码方式，登录页按租户显示已启用的平台（`GET /auth/im/providers`），`/auth/im/{平台}/authorize` 生成授权页地址，state（128 位随机数，缓存 `im:state:` 10 分钟、一次有效）记录租户、用途（登录 / 绑定）和登录后进入的页面（只允许站内路由）；平台授权后跳回前端 `/im-callback`，`POST /auth/im/callback` 用授权码换取成员 userid，按 `sys_im_user` 找到绑定的用户签发令牌（`AuthService.loginAs`，记入登录日志，停用账号不能登录，初始密码仍要求修改），未绑定时提示先绑定。应用首页和消息链接指向免登入口 `/im-login?platform=&tenant=&redirect=`：令牌有效直接进入，否则跳转授权（客户端内静默授权，企业微信区分客户端内网页授权与浏览器扫码）。**绑定**：个人中心「第三方账号」走同一授权流程绑定本人；管理员在「成员绑定」中同步通讯录（按手机号绑定已有账号，手机号重复的不自动绑定；开启「自动创建」时按平台部门树建立部门——同一上级下同名部门直接对应，对应关系存 `sys_im_dept`——并开通账号，登录名为手机号，受套餐账号数限制；只增加和改名，不删除部门、不停用账号），或手工填写 userid。**消息**：`SysMessageService` 写入站内消息后发布 `MessageSentEvent`，`SysImPushService` 在事务提交后异步推送给已绑定成员的应用消息（钉钉工作通知、企业微信应用消息、飞书消息卡片），并按类别发到群机器人（钉钉、飞书支持加签），失败只记日志 | 平台接口在 `system/im`：`ImClient` 的三个实现（`DingTalkClient`、`WeComClient`、`FeishuClient`）封装授权、消息、通讯录、群机器人，`ImHttp` 统一请求和 access_token 缓存（`im:token:`，按租户和平台，配置修改时清理）；接口地址见 `ImProperties`（`lemon.im.*`，Lark 国际版或测试时可改）。新增平台：在 `ImPlatform` 和字典 `sys_im_platform` 中登记，实现 `ImClient`，前端 `utils/im.js` 和集成页面的字段、接入步骤同步修改。测试 `ImIntegrationTests` 用本地 HTTP 服务模拟三个平台 |
| 自定义字段 | 「系统管理 → 自定义字段」为业务记录扩展字段（不改表结构）：业务类型与附件、变更历史相同（`RecordTypeProvider` 登记的类型，如客户、供应商、物料、采购订单），字段有标识、名称、类型（文本、多行文本、数字、日期、下拉、是否）、下拉选项、必填、列表显示、排序。值存 `sys_custom_value`（业务类型 + 记录 ID + 字段标识），读写按业务类型的功能权限和记录的数据权限校验（`SysRecordAccessService`），保存时按类型校验、必填项不能为空；列表批量取值（`POST /system/custom-field/values/batch`，每次最多 500 条）只校验查看权限；删除定义时一并删除值 | 前端 `composables/useCustomFields.js`：`useCustomFields(bizType).wrap(useFormDrawer 选项)` 把值放在表单的 `cf` 中（计入未保存修改），打开时读取、保存业务记录后保存值（create 需返回新 ID）；`<CustomFieldsForm :fields :values="form.cf">` 渲染输入项，`<CustomFieldsView biz-type biz-id>` 只读显示，`useCustomColumns(bizType, list)` 生成列表列（`column.custom`）。已接入客户、供应商、物料、采购订单；其他页面按同样方式接入 |
| 单据打印 | 采购订单、出入库单、调拨单、采购入库 / 销售出库等、记账凭证、往来对账单、财务报表。后端用 JasperReports 生成 PDF，在预览窗口中打印或下载：按纸张自动分页，每页重复表头字段和列头，合计行、附加明细表、备注紧跟明细，签字栏在末页底部，页脚「第 x 页 / 共 y 页」。「系统管理 → 打印模板」按单据配置纸张（A4 / A5 / B5、241mm 连续纸一、二、三等分、自定义）、方向、页边距、字号、标题、表头字段、明细列（显示、顺序、名称、列宽，未设列宽的按内容长度分配）、签字栏，右侧为后端生成的 PDF 预览；需要完全自定义时下载「默认模板」（按当前配置生成的 JRXML），用 Jaspersoft Studio 7 修改后上传，之后按 JRXML 打印。通用设置中配置公司名称（默认为租户名称或环境变量 `VITE_COMPANY_NAME`）。**套打**：在预印的单据纸上只打印数据，「设计套打位置」中可上传扫描的空白单据作底图（只用于对位，存在 `sys_print_template.background`），把标题、单号、表头字段、合计、签字栏拖到对应位置（mm，可设宽度、字号、对齐），设置明细区的首行位置、行高、每页行数和各列的水平位置，整体偏移用于校准打印机；启用后按定位打印（页边距不生效，超过每页行数换页，定位字段每页都打印）。**多份打印格式**（issue #96）：同一单据可以设置多份格式（如销售出库单发货时带单价、金额，给同行或代发第三方时只显示数量），打印模板页面在单据名称下方切换要编辑的格式，可「新增格式」（默认复制当前格式，也可不复制按默认版式）、在「格式设置」中改名称 / 排序 / 启用、设为默认、删除；每份格式有自己的配置、JRXML 和套打底图，每个单据有且只有一份默认格式（不能停用；还有其他格式时不能删除，先把其他格式设为默认）。隐藏单价、金额等列和金额类表头字段在明细列 / 表头字段中取消勾选即可，不需要 JRXML。打印时只有一份启用的格式直接打印（与原来一致），有多份时先弹出格式选择（默认选中用户上次使用的格式，没有时为默认格式；批量打印只选择一次），按选中的格式生成 PDF。销售出库单预置示例格式「发货单（不含价格）」（标题「发货单」，隐藏含税单价、税率、价税合计列和金额类表头字段，不作为默认） | `utils/print.js` 的 `printDocs(doc, 标题, 模板标识)`，doc 为 `{ title, no, fields, columns, rows, totals, sections, signs }`，前端规范化（`toPrintDoc`）并套用模板后 `POST /system/print/pdf`；新单据在 `utils/printTemplates.js` 的 `PRINT_TYPES` 中登记表头字段、明细列、签字栏的名称（与 doc 中一致），模板按名称匹配。后端在 `modules/system/print`：`PrintDesigner` 生成默认版式，`PrintService` 校验、编译（按内容缓存）、填充、导出；`PrintContext` 注册中文字体（PDF 使用阅读器内置的宋体 STSong-Light，不嵌入字库；排版时用服务器上能显示中文的字体测量，服务器应安装中文字体如 fonts-noto-cjk）并使用 JDT 编译表达式。JRXML 可用的参数：`TITLE`、`NO`、`COMPANY_NAME`、`NOTE`，`FIELDS` / `SIGNS` / `TOTALS`（名称 → 文本，如 `$P{FIELDS}.get("供应商")`），`SECTIONS`（`[{title, rows}]`）；明细行字段名为列名（如 `$F{物料名称}`）。名称在后端只保留文字、数字和少量标点后才写入表达式；JRXML 中的表达式是在服务器上执行的 Java 代码，SaaS 模式下只有平台租户能上传。套打设置随打印请求的 `overlay` 传入（`PrintOverlay`），由 `PrintDesigner.overlayDesign` 生成：定位字段放在背景带（每页输出），明细按行高逐行、页头 / 页脚高度限定每页行数。标签仍由前端生成 HTML 打印。多格式：`sys_print_template` 每行一份格式（`name`、`is_default`、`sort`、`status`，唯一键 (`template_key`, `name`, `tenant_id`)）；没有任何记录的单据按内置默认版式，新增第一份格式时先把它保存为默认的「标准格式」。`SysPrintTemplateService`：`GET /system/print-template` 仍返回各单据默认格式的配置（标签、通用设置只有这一份），`GET /system/print-template/formats` 返回全部单据格式（含配置，所有登录用户可读，打印时选择），`POST / PUT / DELETE /system/print-template/formats[/{id}]` 维护格式（沿用 `sys:printTemplate:edit`，新增时 `sourceId` 复制配置、JRXML、底图；设为默认、删除时 `lockByKey` 锁定该单据的格式，保证只有一份默认）；按模板标识的保存配置、恢复默认、JRXML、底图接口带 `formatId` 时操作该格式，不带时操作默认格式。打印请求带 `formatId`，`PrintService` 按它取该格式的 JRXML（不属于该单据或其他租户的格式报「打印格式不存在」），配置已由前端套用。前端：`printTemplates.js` 的 `loadFormats` / `formatsOf` / `formatConfig` / `formatLabel`（预置名称「标准格式」「发货单（不含价格）」按界面语言显示），`print.js` 的 `printDocs` 在多份启用格式时经 `formatPicker` 状态弹出 `components/print/PrintFormatPicker.vue`（挂在 `App.vue`），用户上次的选择保存在个人设置 `printFormats`（`/profile/settings/printFormats`，`{ 模板标识: 格式 ID }`）；打印模板页面的格式管理在 `views/system/print-template/FormatBar.vue`，页面其他区域也拆在同目录：基本设置 `BasicSettings.vue`、JRXML `JrxmlPanel.vue`、套打 `OverlaySection.vue`、字段 / 列 / 签字栏 `SectionRows.vue`、预览 `PreviewPane.vue`，编辑配置的合并与整理在 `templateConfig.js`。新租户由 `SysPrintTenantInitializer` 从平台复制预置的发货单格式（及默认的标准格式）。测试 `PrintFormatTests`（增删改、复制、默认唯一、权限、按格式打印取对应 JRXML、预置格式、租户隔离） |
| 编码规则 | 「系统管理 → 编码规则」按单据配置编号的前缀、日期格式（年月日 / 年月 / 年 / 不含日期）、流水位数和重置周期（每天 / 每月 / 每年 / 不重置），带预览；日期至少要精确到重置周期、前缀不能重复，修改只影响之后的新单据。物料、供应商、客户新增时编码留空则按规则自动生成 | 后端取号 `DocNoService.next(规则标识)`；新单据在本模块的 `XxxDocNos` 中声明 `DocNoCatalog`（`doc(标识, 名称)` 或主数据 `master(...)`），未声明的标识按默认格式生成但不出现在页面中 |
| 字段变更历史 | 修改物料、客户、供应商、采购订单、凭证时记录有变化的字段（修改人、时间、旧值、新值），在详情或「资料」中查看 | 修改后调用 `framework/record/ChangeLogger.log(业务类型, ID, 修改前, 修改后, 字段)`，前端 `<ChangeLogPanel>` |
| 参数设置 | 「系统管理 → 参数设置」（平台专属，所有租户共用，修改后立即生效）。**基本设置**：系统名称（登录页、侧边栏、浏览器标题）、登录页是否显示演示账号、页面水印（平铺当前用户姓名、账号和日期）。**登录与会话**：登录验证码（关闭 / 每次登录 / 密码输错后，算术题或 4 位字母数字，2 分钟有效、校验一次作废，验证码错误不计入锁定次数）、密码错误锁定次数和时长、登录有效期、同一账号只允许一处登录（新登录让之前的会话下线）。**密码策略**：最小长度、复杂度（字母和数字 / 大小写字母和数字 / 字母数字和特殊字符，前端校验与随机密码同步）、有效期（过期后登录要求修改）、自动开通账号的初始密码（须符合密码策略）。**文件上传**：附件大小上限 | 参数定义在 `framework/setting/Setting`（分组、类型、范围、默认值），只保存修改过的参数（`sys_config`，缓存 `settings:all`），业务代码通过 `SettingService` 读取；默认值优先取配置文件（`lemon.security.*`、`lemon.jwt.expire-hours`、`lemon.user.initial-password`）。前端公开配置 `/auth/config` 在进入页面前加载（`store/config`），新增参数时在 `Setting` 中声明即可出现在页面 |
| 选人 | 业务表单中选择内部人员（业务员、负责人、经办人、店铺负责人等）统一用 `components/common/IdentityUserSelect.vue`（接口 `GET /workflow/identity/users`，登录即可访问，`SysFlowIdentityProvider.searchUsers`），审批人、转交人用 `UserPicker` + 同一接口，小程序转交也用它。只返回启用的用户；业务模块用 `UserLookup.require` / `requireActive` 校验负责人。部门负责人、部门添加成员用 `/system/user?internal=true`（`pageInternalUser`）。下拉选项显示「昵称 · 部门（用户名）」，同名人员按部门和用户名区分。人员字段存的是用户 ID（`sys_user.id`） | 新的选人字段用 `IdentityUserSelect`，保存时用 `UserLookup.require(Active)` 校验 |
| 登录安全 | 连续登录失败锁定账号（不存在的用户名同样计数，管理员重置密码或在缓存监控中清除「登录失败」后解锁）；管理员新建、重置的密码和过期的密码在登录后提示本人修改；验证码、锁定次数、密码策略见「参数设置」 | `PasswordPolicy`、`CaptchaService` |

## 小程序

`lemon-mp` 是 uni-app（Vue 3）项目，编译为微信小程序，只放随时随地、操作轻、能用上手机能力（扫码、拨号、振动）的功能，接口与 Web 端共用。功能取舍、开发命令、设计规范和前端约定见 [lemon-mp/README.md](../lemon-mp/README.md)。

| 功能区 | 页面 | 后端接口 | 入口权限 |
| --- | --- | --- | --- |
| 审批 | 底部导航「审批」：待办 / 已办 / 我发起的 / 抄送我的；详情（业务信息或表单字段、审批记录），同意、拒绝、转交、撤回；发起申请（按设计器表单渲染，支持全部字段类型） | `/workflow/task/*`、`/workflow/instance/*`、`/workflow/copy`、`/workflow/start/*`、`/workflow/identity/users` | `wf:task:todo` / `wf:task:done` / `wf:instance:mine` / `wf:copy:list`；发起 `wf:start:list` |
| 电商（`pkg-ecom`） | 经营数据（区间指标、实时销量、趋势、店铺 / SKU 排行、平台占比）；平台订单列表与详情（审核、挂起 / 取消挂起、备注、重新回传发货）；扫描发货；头程货件与签收；退货退款的收货与退款 | `/ecom/dashboard/*`、`/ecom/report/trend`、`/ecom/order/*`、`/ecom/package/scan`、`/ecom/inbound/*`、`/ecom/return/*` | `ecom:dashboard:list`（排行还要 `ecom:report:list`）、`ecom:order:list`、`ecom:package:ship`、`ecom:inbound:list`、`ecom:return:list`，操作按钮的权限与 Web 端相同 |
| 工作台、消息 | 今日 / 昨日 / 本月销售概览（`ecom:dashboard:list`）、经营概览、首页待办（点击按链接转到小程序页面，没有对应页面的提示在电脑端处理）、功能入口；站内消息与未读数；通知公告（工作台入口、消息页的未读公告提示，列表与详情，`pkg-notice`，正文用 `rich-text` 显示，附件下载后打开） | `/dashboard/business`、`/dashboard/todos`、`/system/message/*`、`/system/notice/my*` | 登录即可 |
| 销售 | 快速开单（销售出库直接开单）；商品速查（库存与价格、图片、库存分布、售价 / 进价历史）；单据草稿（销售出库、采购入库草稿的审核记账、删除） | 快速开单 `/scm/salesOut`、`/scm/pricing/default`、`/scm/pricing/reference`、`/wms/material/{id}/units`；单据草稿 `/scm/{salesOut,purchaseIn}/drafts/*`；商品速查 `/scm/quick-lookup/*`、`/profile/settings/quickLookup` | 快速开单 `scm:salesOut:add`（且业务参数 `scm.directDoc.enabled` 开启）；商品速查 `scm:quickLookup:list`；单据草稿 `scm:salesOut:list` / `scm:purchaseIn:list`（且业务参数 `scm.tradeDoc.draft` 开启），审核 `scm:{kind}:post`、删除 `scm:{kind}:add` |
| 扫码作业 | 库存查询（有 `wms:stock:cost` 时显示均价、库存金额）与经营历史（`/wms/stock/history`）、扫码收货、快速入库（采购入库直接开单）、上架、盘点（与 Web 端移动作业 `/m` 逻辑一致，盘盈行可填成本价） | `/wms/*`、`/scm/purchaseIn`、`/scm/supplier/options` | `wms:stock:list`、`scm:purchaseIn:add`（快速入库还要业务参数 `scm.directDoc.enabled` 开启）、`wms:transfer:add`、`wms:check:edit` |

入口在 `src/config/entries/<区>.js` 中登记（`ecom`、`approval`、`notice`、`wms`），图标颜色按分组统一；按权限、业务参数显示；首页待办、消息中的链接按登记的 Web 端路由前缀转到小程序页面。

**快速开单**（`pkg-wms/sale`）：与 Web 端销售出库「直接开单」相同的接口和规则（隐式订单、信用额度、整单优惠分摊、应收、成本都由后端处理）。选客户、仓库（记住上次选择）、业务员（默认客户负责人，没有时为制单人），扫码（物料条码 / 包装条码按换算比例累加）或搜索商品，单价按 `/scm/pricing/default` 带出并显示价格来源，可选发票类型（业务字典 `scm_invoice_kind`，选择后明细税率统一调整为该税率，每行可再修改税率），新明细的税率为发票类型的税率，没有时为业务参数「默认税率」；「价格参考」只取 `/scm/pricing/reference` 的销售历史（该客户的历史售价、全部客户的最近售价，点击使用）；每行按先到期先出自动选择库位批次（可改），序列号物料扫描序列号；物料有辅助单位时每行可选录入单位（`/wms/material/{id}/units`，扫包装条码新增的行默认该包装单位，序列号物料只按基本单位），数量、单价按所选单位录入，默认价、价格参考、库存比较和提交都折算为基本单位（基本数量 = 数量 × 换算率，基本单价 = 单价 ÷ 换算率，行金额按基本数量 × 基本单价显示，与后端一致），`unitName` 透传到隐式订单明细；业务参数 `scm.salesOut.lineWarehouse` 开启时每行可另选仓库（默认同表头，库位批次按本行仓库加载，只在与表头不同时提交）；整单优惠可直接录入或抹分 / 抹角 / 抹元；可填写运费（`pkg-wms/sale/SaleFreight.vue`，与 Web 端销售出库相同：本公司承担 / 代垫运费，现付选付款账户 `/fin/account/options` + `/fin/account/scopes`，月结选承运商 `/scm/supplier/carrier-options`）。工作台入口登记了 `rule: 'scm.directDoc.enabled'`：小程序的入口可按布尔型业务参数隐藏（`store/bizRules.js` 读取 `/system/biz-rule/values`，只能读后端 `publicKeys` 声明的参数），页面打开时再检查一次。审批详情中整单优惠类变量（`wholeDiscount*`）全部为 0 时不显示。

**商品速查**（`pkg-wms/lookup`）：接口、价格权限、个人设置与 Web 端「商品速查」相同（见供应链「商品速查」）。顶部搜索框输入名称 / 规格 / 简拼（防抖搜索、触底加载），「显示价格」打开查询价格设置（`LookupSettingSheet`，按进货类 / 成本 / 销售类分组，没有权限的置灰）。每个商品有「库存」「价格」两块，点击打开同一个详情弹层（`LookupDetailSheet`）并定位到对应分段：库存（各仓库 / 批次，有 `wms:stock:list` 时可转到经营历史）、售价 / 进价（历史参考，按权限显示，可进入交易历史 `lookup/trades`、价格参考 `lookup/reference`）、图片（点击放大）。**语音输入**：小程序没有内置语音识别 API，默认使用输入法的语音输入（微信键盘、系统输入法的麦克风，无需配置）；需要「按住说话」时接入微信官方「同声传译」插件（`pkg-wms/lookup/voice.js`，在小程序后台添加插件并在 `pages.json` 的 pkg-wms 分包声明 `plugins.WechatSI` 后自动出现按钮，见 lemon-mp/README.md；未添加就声明会导致无法编译，所以默认不声明）。

**扫描发货**（`pkg-ecom/scan-ship`）：摄像头连续扫描或扫码枪 / 手工输入，扫到即调用 `/ecom/package/scan` 发货，不再二次确认。处理中扫到的码排队依次提交，本次已发货的码不重复提交；网络中断、结果不明时提示再扫一次，由后端返回是否已发货。发货要等平台回传，请求超时放宽到 45 秒（`utils/request.js` 的 `timeout`）。

**盘点**：没有扫描库位就扫商品，而该商品的账面库存都在具体库位上时，提示先扫库位，避免记成「未指定库位」的盘盈；账面没有库位的商品不受影响。

**手机开单的保存、草稿与打印**：快速开单、快速入库、扫码收货的保存按钮统一由 `pkg-wms/tradeSave.js` 决定（与 Web 端出入库表单一致）：业务参数「进销存单据先存草稿」关闭时只有「保存」（保存即审核）；开启且有审核权限（`scm:{kind}:post`）时为「存草稿」+「保存并审核」，没有审核权限只有「存草稿」。**快速入库**（`pkg-wms/purchase`）：采购入库直接开单（`POST /scm/purchaseIn`，`orderId` 为空 + 供应商 `partnerId`），选供应商（`/scm/supplier/options` 分页搜索）、仓库（记住上次选择）、发票类型、入库日期，扫码 / 搜索商品（扫库位条码设为当前库位），含税单价按 `/scm/pricing/default`（`kind=PURCHASE`：供货价 → 最近进价 → 参考成本价）带出，可选辅助单位（折算规则同快速开单，复用 `pkg-wms/sale/lines.js`），批次物料必须填批次号（可填有效期），序列号物料扫描序列号，库位不选时保存前按上架策略推荐（`fillPutaway`）。**单据草稿**（`pkg-wms/draft`）：分段列出销售出库 / 采购入库的草稿（按列表权限显示分段，可按单据号搜索），详情显示表头和明细，「审核记账」调用 `POST /scm/{kind}/drafts/{id}/post`、「删除」调用 `DELETE /scm/{kind}/drafts/{id}`。**打印 / 分享 PDF**（`pkg-wms/print.js`）：保存并审核、草稿审核成功后询问是否打印（需要 `scm:{kind}:list` 读取单据详情）；按 Web 端 `TradeDocDetail` 的打印内容组装单据（匹配键取 Web 端语言包 `zh-CN/print.js` 的打印名称，显示名称按界面语言），套用打印模板（`/system/print-template`，隐藏 / 排序 / 改名 / 纸张；上传了 JRXML 的由后端按 JRXML）。**打印格式**与 Web 端一致：读取 `/system/print-template/formats`，该单据只有一份启用的格式时直接按它生成，有多份时先用 action sheet 选择（上次使用的格式排在最前并标注「上次使用」，没有时为默认格式；微信 action sheet 最多 6 项，超过时每页 5 项加「更多格式…」），选择保存在个人设置 `printFormats`（与 Web 端共用），按所选格式的配置组装并在请求中带 `formatId`（后端取该格式的 JRXML）；没有保存过格式的单据按默认版式。调用 `POST /system/print/pdf` 生成 PDF，写入 `wx.env.USER_DATA_PATH` 后用 `uni.openDocument({ showMenu: true })` 打开，用户在右上角菜单转发或用其他应用打开打印（小程序不能直接连接打印机）；H5 调试时在新窗口打开。采购订单、电商平台订单的手机录入暂未提供（字段多、需审批或由导入 / 同步产生，仍在电脑端），订单入库可用扫码收货。

为小程序补充的后端：`POST /system/attachment/batch?bizType=`（body 为记录 ID 列表，按记录分组返回附件信息，与自定义字段的批量取值一样只校验业务类型的查看权限，下载时仍按记录的数据权限校验）。库存查询、快速开单的商品搜索显示物料主图缩略图（物料下拉、库存查询返回的 `imageUrl`，`utils/request.js` 的 `fileUrl` 转为完整地址，库存查询点击缩略图查看大图），库存明细显示批次的生产日期。

**登录与绑定**：一个小程序只有一个 AppID，SaaS 模式下所有租户共用，AppID / AppSecret 是平台级配置 `lemon.miniapp.app-id` / `app-secret`（环境变量 `LEMON_MINIAPP_APP_ID` / `LEMON_MINIAPP_APP_SECRET`，为空时不能用微信登录），不放在「第三方集成」中按租户配置。绑定关系存 `sys_miniapp_user`（租户 + 用户 + openid，每个租户中一个微信绑定一个用户、一个用户绑定一个微信）；登录时还没有租户，`SysMiniappUserMapper.selectByOpenid` 跨租户查询（`@InterceptorIgnore`）。`POST /auth/miniapp/login` 用 `wx.login` 的 code 调用 code2Session 换取 openid：只有一个可登录的绑定（租户可用、用户启用）时直接签发令牌（`AuthService.loginAs`，登录日志记「微信小程序登录」）；否则返回会话标识（openid 缓存在 `mp:session:` 下 10 分钟，不返回前端）和可选租户，前端再调用 `/auth/miniapp/choose` 选择租户，或 `/auth/miniapp/bind` 用账号密码登录（与 `/auth/login` 相同的校验，`AuthService.authenticate`）并绑定当前微信（替换该微信在本租户的绑定和该用户原来的绑定）。`switchAccount` 为真时不自动登录，用于绑定另一个账号；`/auth/miniapp/unbind` 解除当前用户的绑定。

**审批提醒（订阅消息）**：在公众平台「订阅消息」中选用一个模板（如「待办审批提醒」），配置 `lemon.miniapp.subscribe.template-id`（环境变量 `LEMON_MINIAPP_SUBSCRIBE_TEMPLATE_ID`）和模板中标题、内容、时间对应的字段名（`title-field` / `content-field` / `time-field`，默认 thing1 / thing2 / time3），`categories` 为推送的消息类别（默认审批）。`SysMiniappPushService` 监听 `MessageSentEvent`，事务提交后异步给绑定了微信的接收人发送订阅消息（thing 字段截断为 20 个字符，点击打开审批页）；用户没有授权时微信返回 43101，跳过；失败只记日志。access_token 由 `WeChatMiniClient` 获取并缓存（`mp:token`，所有租户共用，令牌失效时重取一次）。小程序在用户点击时申请授权，见 lemon-mp/README.md。

测试 `MiniappAuthTests` 用本地 HTTP 服务模拟 code2Session、access_token 和订阅消息，`MiniappSupportTests` 覆盖批量取附件等小程序用到的接口。

**暂未提供**：电商平台订单的查看与出库发货、头程货件签收等电商操作（在电脑端处理）；抄送已读状态。

## 多语言

界面和后端提示支持简体中文（默认）和英文，顶栏和登录页右上角切换语言（保存在浏览器中，切换后刷新页面；没有选择过时英文浏览器显示英文）。

**前端**（vue-i18n，`src/locales`）
- 语言包按模块拆分：`locales/<语言>/<模块>.js` 默认导出对象，键为 `<模块>.<页面>.<文字>`（如 `fin.voucher.title`），两种语言的键必须一致。通用词在 `common.js`（操作、字段、状态、提示、校验），固定路由标题在 `route.js`，布局和请求提示在 `layout.js`。
- 模板中用 `$t('…')`，`<script setup>` 中用 `useI18n().t`，普通 js 模块用 `import { t } from '@/locales'`。切换语言会刷新页面，模块顶层用 `t()` 定义的列、选项、校验规则不需要写成 computed。插值写 `{name}`；`@ | $ { }` 是 vue-i18n 的特殊字符，要写成 `{'@'}`。整句带参数翻译，不要拼接中英文片段（语序不同）。
- 菜单名称按菜单 ID 翻译（`locales/en-US/menu.js`，`store/user.js` 的 `translateMenus`），字典标签按字典类型和值翻译（`locales/en-US/dict.js`，`store/dict.js`）；中文直接使用数据库中的名称，没有译文时显示原名称。新增菜单、字典时补充英文。
- Ant Design 组件和 dayjs 按界面语言切换（`App.vue`），请求带 `X-Lang` 请求头。
- 打印：表头字段、明细列、签字栏的匹配键始终是中文名称（`printTemplates.js` 的 `PRINT_TYPES`，由 `locales/zh-CN/print.js` 生成），显示名称按界面语言翻译，已保存的打印模板和上传的 JRXML 在两种语言下都能匹配（调用约定见 `utils/print.js` 顶部注释）。
- 检查：`npm run i18n:check [路径…]` 检查两种语言的键是否一致、代码中使用的键是否存在、代码中是否残留中文（注释和 console 除外；有意保留的中文在行内写 `i18n-ignore`），最后检查枚举常量是否与后端一致（见下一条）。
- 状态 / 类型常量：前端比较状态、类型等取值时用 `@/constants/enums` 中的常量（如 `record.status === WorkOrderStatus.DRAFT`、`[OrderStatus.APPROVED, OrderStatus.PARTIAL].includes(d.status)`），不写 `'DRAFT'` 这样的字面量。该文件由 `npm run gen:enums`（`scripts/gen-enums.mjs`）从后端 lemon-common / lemon-framework / lemon-modules 中文件名与枚举同名的 Java 枚举生成，不要手工修改，后端新增或修改枚举后重新生成；导出名为 Java 简单类名，多个模块有同名枚举时加模块前缀。业务字典（租户可扩展的分类）、类内部的嵌套枚举和前端自己合成的取值不在其中，仍用字面量或在页面中定义常量。

**后端**（Spring 标准国际化：`MessageSource` + 资源包 + `LocaleResolver`）
- 消息在各模块的资源包 `src/main/resources/i18n/<模块>.properties`（默认，简体中文）和 `<模块>_en.properties`（英文），`common/i18n/Messages` 启动时自动发现 classpath 下全部资源包，同一实例注册为 Spring 的 `messageSource`。键为 `<模块>.<分类>.<名称>`，分类：`error` 业务异常、`valid` 校验、`text` 返回前端的文字、`label` 名称、`enum` 枚举名称。参数按 MessageFormat 写作 `{0}`，文字中的单引号写成两个；参数一律按字符串填入（数字不加千分位）。
- 语言由标准请求头 `Accept-Language` 决定（`framework/config/I18nConfig` 的 `AcceptHeaderLocaleResolver`，支持 zh-CN、en，默认 zh-CN；安全过滤器等在 Spring MVC 之前输出的提示由同一配置中的过滤器提前设置语言）。没有请求头、不在请求中（定时任务、异步线程）时为中文，不按服务器的系统语言；测试默认中文。前端请求带界面语言的 `Accept-Language`。
- 业务异常：`new BizException("system.error.usernameExists", username)`，全局异常处理按请求语言取消息，`getMessage()` 为中文（日志）。校验注解：`@NotBlank(message = "{system.valid.usernameRequired}")`，由 Bean Validation 通过 `messageSource` 按请求语言插值。其他返回前端的文字：`Messages.get(键, 参数…)`。
- 跨模块的名称（编码规则目录、业务参数、记录类型、流程业务名称和变量、首页待办标题、定时任务名称、参数设置、引用检查名称、功能模块目录、枚举名称）：声明处写消息键（在声明模块的资源包中登记），输出处 `Messages.get(名称)`。
- 存入数据库的内容不翻译（站内消息、操作日志标题、单据和凭证摘要、自动生成的业务数据、推送到钉钉等平台的消息）：保留中文，或用 `Messages.get(Messages.DEFAULT_LOCALE, 键)` 取中文，不能按当前请求的语言生成。
- 检查：`python3 scripts/check_i18n.py [模块目录…]` 检查资源包（中英文键、占位符一致、英文中没有中文、单引号转义）、代码中使用的键是否存在、Java 代码中是否残留中文字符串（有意保留的在行内写 `// i18n-ignore`）。

**新增一种语言**：`locales/index.js` 的 `LOCALES` 加一项并新建 `locales/<语言>/` 下全部文件（键与 zh-CN 一致）；后端 `Messages.SUPPORTED_LOCALES` 加上该语言并为各模块新建 `<模块>_<语言>.properties`；`App.vue` 中加上 Ant Design 和 dayjs 的语言包。

## 界面设置

顶栏的「界面设置」按钮打开右侧抽屉，修改立即生效（实时预览），底部「恢复默认」（保留侧边栏折叠和语言）。

**设置项**（`lemon-web/src/utils/uiSettings.js`：默认值、预设主题色、取值校验 `normalizeSettings`）
- 主题模式：浅色 / 深色 / 跟随系统（默认，随系统切换）。`appStore.dark` 是实际是否深色，`html[data-theme]` 随之切换，深色样式仍写在非 scoped 的 `html[data-theme='dark'] ...` 中。
- 主题色：10 个预设（拂晓蓝为品牌色和默认值）+ 自定义取色。`App.vue` 把它作为 `colorPrimary` / `colorInfo`（链接色由 colorInfo 派生）交给 Ant Design，派生色由算法生成，深浅色各自正确；`components/ThemeVars.vue` 用 `theme.useToken()` 把派生后的 token 写成 html 上的 CSS 变量：`--app-primary`、`--app-primary-bg`、`--app-primary-hover`、`--app-primary-border`，以及 `--ant-color-primary`、`--ant-color-primary-bg`、`--ant-color-success` / `warning` / `error`、`--ant-color-text-tertiary` 等（Ant Design Vue 4 本身不输出 CSS 变量）。**自定义样式中的强调色一律用这些变量**，需要半透明时写 `color-mix(in srgb, var(--app-primary) 20%, transparent)`，不要写死 `#1677ff`、`rgba(22, 119, 255, …)`；图表系列色、状态色（运行中、等级等）、第三方品牌色是数据颜色，不跟随主题色。
- 布局（`layout/BasicLayout.vue` 按 `appStore.layout` 组合）：
  - `mix` 顶部模块 + 侧边菜单（默认）：顶栏切换模块，侧边栏显示当前模块的分组和页面（`SideMenu` 的 `module` 模式）。
  - `side` 侧边菜单：全部模块、分组、页面的多级树（`SideMenu` 的 `tree` 模式，分组也是可折叠的子菜单，展开一个模块时收起其他模块），顶栏显示面包屑。
  - `top` 顶部菜单：没有侧边栏，`TopMenu` 把全部菜单显示为水平菜单，模块的下拉面板按分组排成多列（`style.css` 的 `.top-menu-popup` / `.top-menu-cols-N`），放不下的模块收进「…」。
  - `column` 双栏：最左一列 `ModuleRail` 显示模块图标和名称，第二栏显示当前模块的分组和页面，收起时第二栏隐藏；首页等不属于模块的页面只显示模块栏。
  - 菜单项统一由 `layout/menuItems.js` 的 `toMenuItems` 从 `/auth/menus` 生成（已按权限过滤），各布局的高亮都按当前路由；多标签页、菜单搜索、面包屑与布局无关。小于 768px 时不区分布局，统一使用抽屉菜单；768 ~ 1199px 侧边栏默认收起。移动作业（`MobileLayout`）、打印等独立页面不使用后台布局，不受影响。
- 显示多标签页、紧凑模式（`theme.compactAlgorithm`）、侧边栏折叠、界面语言。没有提供「固定顶栏」（页头本来就固定，只有内容区滚动）、圆角和侧边栏宽度（收益小，保持简洁）。

**保存**：每个用户一份，服务端为准、浏览器缓存。
- 后端：表 `sys_user_setting`（`user_id`、`setting_key`、`setting_value` JSON 文本，唯一约束 `(user_id, setting_key, tenant_id)`），`UserSettingService` 只读写当前登录用户的设置；接口 `GET` / `PUT /profile/settings/{key}`（界面设置的 key 为 `ui`，整体替换；key 为小写字母开头的字母、数字、下划线，内容必须是 JSON 对象、不超过 8000 字符，每人最多 20 项；较频繁，不记操作日志）。登录后 `/auth/info` 的 `uiSettings` 一并返回，不再单独请求；删除用户时一并删除。只在登录后读一次，按唯一索引查询，不加缓存。以后新增个人设置（如表格列设置）用新的 key，不必加表。
- 前端（`store/app.js`）：修改后立即写入本地缓存 `lemon_erp_settings`，800ms 防抖保存到服务端，退出登录前、页面关闭时（`keepalive` 请求）把未保存的修改发出。登录后应用服务端的设置；服务端还没有时把本地设置（含旧版本只有 `{ dark, collapsed }` 的本地设置）上传。登录页使用本地缓存的上次设置。演示模式下所有人共用账号，只保存在本地。
- 语言：切换语言仍保存在浏览器（`lemon_erp_locale`，登录页也能切换），已登录时同时写入界面设置的 `locale`；在没有选择过语言的浏览器上登录时采用服务端保存的语言（刷新一次页面），选择过的以本浏览器为准。

## 数据校验与主数据保护

- **删除主数据**：删除物料、仓库、客户、供应商、用户、部门前，各业务模块检查自己的单据是否引用（`framework/ref/ReferenceChecker`，每个模块一个 `XxxReferenceChecker` + `XxxRefMapper.xml`），被引用时只能停用。新增业务表引用主数据时，在对应模块的 `XxxRefMapper.xml` 中加一行。
- **合并客户 / 供应商**：重复的资料用「合并到…」把业务数据迁到保留的资料（`framework/ref/PartnerMergeHandler`，每个模块一个 `XxxPartnerMergeHandler` + `XxxMergeMapper.xml`，见「供应链管理 → 资料合并」）。新增业务表引用客户 / 供应商时，除了 `XxxRefMapper.xml`，还要在 `XxxMergeMapper.xml` 中登记影响范围和迁移。
- **停用**：停用的物料、仓库不能再入库，但剩余库存可以出库、调出、退货。
- **操作日志脱敏**：密码、API Key、渠道授权等密钥完全隐藏，身份证号、银行卡号、手机号保留首 3 位和末 4 位（`OperLogAspect`）。
- **电商引用检查**：物料、仓库、客户、供应商、用户被店铺、在线商品、订单、货件、物流渠道引用时同样不能删除（`EcomReferenceChecker`）；店铺有在线商品或订单时只能停用。

## 数据访问规范

- **SQL 只写在 XML 里**：自定义 SQL 统一放在各模块的 `src/main/resources/mapper/<模块>/*.xml`，Java 代码里不写 SQL 字符串。单表的简单条件查询可以用 MyBatis-Plus 的 `Wrappers`。
- **复杂查询必须写 XML**：多表关联、分组统计、批量写入、清空表都写在 XML 里，并保证性能。
  - **统计放在数据库里做**：用 `GROUP BY` / `COUNT` 在数据库聚合，不把明细查到内存再算。示例：`DashboardMapper.xml` 的登录趋势、首页计数。
  - **批量写入用一条 SQL**：用一条 `INSERT ... VALUES (...), (...)`，不在循环里逐条插入。示例：`SysRoleMenuMapper.insertBatch`。
  - **关联查询一次查完**：用 JOIN 一次查出，避免 N+1 查询。示例：`SysRoleMapper.selectRoleNamesByUserId`。
  - **清空大表用 TRUNCATE**：不要逐行 DELETE。示例：`SysOperLogMapper.truncate`。
  - **不对索引列套函数**：WHERE 里对索引列只写范围条件，比如 `login_time >= ?`，不写成 `DATE(login_time) = ?`，否则索引会失效。
- **列表只查需要的列**：大字段（请求参数、返回结果等）和敏感字段（密码）不在列表里返回，详情接口再按主键查询。
- **索引**：WHERE、JOIN、ORDER BY 用到的列要有索引，关联表的反向查询也要建索引，比如 `sys_user_role.role_id`。统计类查询尽量做到只读索引就能出结果。
- **兜底防护**：分页单页最多 500 条（`MybatisPlusConfig.MAX_PAGE_SIZE`）；不带 WHERE 的 UPDATE、DELETE 会被拦截。
- **Redis 批量读写**：批量读取用 `CacheService.getAll`（Redis 实现是一次 `MGET`）；只需要数量时不读取值。
- **主数据检索与下拉（issue #86）**：客户、供应商、物料（含 SKU）、用户、店铺等可能上千条的资料，下拉接口一律分页（`current` / `size`，默认 20、每页最多 50，不查总数），并支持 `ids`（按 ID 取已选记录、含停用的，供编辑回显）；仓库、库位、单位、字典、部门、科目、物流渠道等数据量小的仍一次性加载（库位按仓库加载并在页面内缓存，移动端扫码按编码在列表中匹配）。
  - 关键字匹配规则（`framework/data/SearchKeys`）：原字段包含关键字（物料：编码、名称、规格、条码；客户 / 供应商：编码、名称、联系人、电话），或**检索列** `search_key` 包含规范化后的关键字（转小写、去掉空格、斜杠、横线、括号等分隔符）。检索列由各字段计算，空格分隔多段：去掉分隔符的小写串（「12/R60 34TH」→ `12r6034th`）、只含数字的串（→ `126034`）、拼音首字母（「深圳智控」→ `szzk`，字母数字原样保留），所以「126034」「12r60」「szzk」「深圳 智控」都能检索到；各字段分段存放，关键字不会跨字段匹配。拼音用 pinyin4j（BSD，版本在 `libs.versions.toml`）：多音字取第一个读音（少数常用字在 `SearchKeys.PREFERRED` 中修正，如厦 x、长 c），含多音字时另存一份第二读音的首字母串（「重庆银行」同时有 `zqyx`、`cqyh`）；同一名称中多个多音字需要不同读音组合的匹配不到，可用汉字或编码检索。下拉和列表（物料管理、客户、供应商、款式）共用同一规则（各 Service 的 `keywordMatch`）。
  - 检索列的维护：实体实现 `Searchable`（`searchTexts()` 返回参与检索的字段，`searchKey` 加 `@JsonIgnore`）；插入时由 `MybatisPlusConfig` 的插入拦截器自动计算（导入、多规格生成 SKU、租户初始化等所有插入路径），修改后 Service 调用模块中声明的 `SearchKeyTable` Bean 的 `refresh(修改后重新读取的记录)`（如 `WmsSearchKeys`、`ScmSearchKeys`）；检索列为 NULL 的行（init.sql 初始数据、直接写库新增的记录）由 `SearchKeyBackfill` 在应用就绪后回填全部租户（只处理 NULL 行、按主键每批 500 行、可重复执行，多实例同时回填写入的值相同；回填完成前仍可按编码、名称检索）。修改计算规则时，把相应表的 `search_key` 置为 NULL 即可按新规则重算。新增需要检索的资料按同样方式接入。
  - 性能与索引：关键字是前后模糊的 `LIKE '%…%'`，不能使用 B-tree 索引，也不对列套函数；下拉按编码排序取一页（`ORDER BY code LIMIT n`），可沿编码唯一键 `(code, tenant_id)` 顺序扫描、找够一页即停止，没有关键字时只读一页；有关键字时最坏情况扫描本租户的全部行（单表、只比较几个短列，十万行以内为毫秒到几十毫秒级）。数据量达到百万级时可考虑 MySQL ngram 全文索引（H2 不支持，未采用）。

## 单据开发的公共组件

新写单据时直接使用下面的组件，不要在业务 Service 中重复实现：

| 场景 | 组件 | 说明 |
| --- | --- | --- |
| 接入审批 | `framework/workflow/ApprovalFlow`、`ApprovalSupport` | 在 Service 中声明 `ApprovalFlow` 常量（流程标识 + 业务标识前缀，前缀上线后不能修改）。提交用 `approvalSupport.submit(flow, id, 变量, 直接审核, 改为审批中, 记录实例ID)`（流程未发布时直接审核；变量需要查询时传 `Supplier`）；创建即审批中或有条件才审批的用 `isAvailable` + `start`；撤回用 `cancelIfRunning`。审批结果在 `@EventListener` 中用 `FLOW.onFinished(e, (id, approved) -> ...)`，需要区分驳回和撤销时用 `onFinishedWithStatus` |
| 状态流转 | `framework/data/StatusTransitions` | 按原状态条件更新：`change`（失败抛出提示刷新的异常，可追加其他字段）、`tryChange`（返回是否成功）、`changeFromAny` / `tryChangeFromAny`（多个原状态）。wrapper 更新不会自动填充 `updateTime`，需要时在追加字段中设置 |
| 按数据权限读取单据 | `framework/security/datascope/DataScopes` | `load(rule, loader)`；`require(rule, loader, [校验,] 不存在的消息键)`，看不到的数据视为不存在 |
| 明细行整体替换 | `framework/data/DetailLines` | `replace(mapper, 单据字段, 单据ID, 明细, 设置单据ID, 批量插入)`：先删后用 XML 中的多值 INSERT 插入 |
| 只取前几条 | `framework/data/Queries` | `first(mapper, wrapper)`、`limit(mapper, wrapper, n)`：由分页插件按方言生成 LIMIT，不在 Java 中写 `.last("LIMIT 1")` |
| 金额、数量 | `common/util/Decimals` | `nz`、`sum`、`money`（2 位）、`qty`（4 位）、`percent`、`HUNDRED`；精度约定：金额 2 位、数量和单价 4 位，HALF_UP |
| 制单人 | `MybatisPlusConfig.CreateByInnerInterceptor` | 插入实体时 `createBy` 为空则自动填当前登录用户，不用手工赋值；实体的 `createBy` 在 JSON 中只读，前端传入的值不会被接收。用 mapper XML 多值 INSERT 插入的仍需自己赋值 |

## 目录结构

Gradle 多模块项目，Java 包名与模块一一对应（`com.lemon.erp.common`、`com.lemon.erp.framework`、`com.lemon.erp.modules.<模块>`）：

```
lemon-ecom
├── settings.gradle             模块清单
├── gradle
│   ├── libs.versions.toml      依赖版本目录，各模块通过 libs.xxx 引用
│   ├── build-logic             构建约定插件 lemon.java-conventions（Java 17、Spring Boot BOM、Lombok、编译参数、JUnit 5）
│   └── wrapper
├── lemon-common                通用层：与业务无关、可被任何模块引用
│   └── common
│       ├── base                BaseEntity（id、创建/更新时间）、TreeEntity（树形实体：parentId、sort、children）
│       ├── dto / result        通用请求体、统一返回 R、分页结果 PageResult
│       ├── exception           BizException、全局异常处理
│       ├── util                请求 IP、User-Agent 解析、TreeUtils、Decimals
│       └── validation          校验分组 Create / Update
├── lemon-framework             框架层：基础设施，不依赖任何业务模块
│   └── framework
│       ├── upgrade             数据库升级 SchemaUpgrader（见「数据库升级」）
│       ├── cache               CacheService（Redis / 内存两种实现，按 lemon.cache.type 切换）
│       ├── config              MyBatis-Plus、Security、JWT、异步 / 定时 / 重试、上传、静态资源
│       ├── security            JWT 过滤器、会话 TokenService、@ss 权限判断；datascope 数据权限
│       ├── tenant / dict / rule / setting / period / demo   多租户、字典、业务参数、参数设置、期间锁、演示模式
│       ├── log / file / excel / ip / job / message / todo / record ...
│       └── workflow / org / finance / ref / ai ...   业务模块之间的契约接口与事件（见「工作流」「业务联动」「智能（AI）」）
├── lemon-modules               业务模块，每个模块包含自己的 Java 代码和 mapper XML
│   ├── lemon-system            系统管理：登录、用户、部门、角色、菜单、字典、租户、打印、通知公告、第三方集成、个人中心
│   ├── lemon-monitor           系统监控：在线用户、操作/登录日志、服务监控、缓存监控、定时任务
│   ├── lemon-workflow          流程中心：Flowable 集成、流程模型、发起与审批（见「工作流」）
│   ├── lemon-dashboard         首页工作台
│   ├── lemon-wms               仓库管理：仓库、库位、物料、出入库 / 调拨 / 盘点、库存、批次与序列号、实时成本
│   ├── lemon-scm               供应链：供应商、客户、采购订单、出入库与退货、直接开单、商品速查、价格
│   ├── lemon-fin               财务：科目、凭证、结账、账簿报表、应收应付、收付款、资产、成本、预算、币种汇率
│   ├── lemon-ecom              跨境电商：店铺、在线商品、平台订单、退货退款、头程货件、物流渠道、平台结算、广告、平台仓库存、补货、看板与利润分析；进销存报表（jxc）；子包 customs 报关、freight 货代询价、fba/inbound 入库计划、mcf 多渠道配送、notify 亚马逊通知、feed、vat、transparency、aplus、traffic
│   └── lemon-ai                智能：大模型客户端（OpenAI 兼容）、AI 设置与用量、AI 问数、智能录入、数据整理、智能报告、AI 能力注册表（只依赖 framework）
│       （每个模块：src/main/java/.../modules/<模块>/{controller,service,mapper,entity,dto,model}
│                   src/main/resources/mapper/<模块>/*.xml、i18n/<模块>.properties）
├── lemon-admin                 启动模块：组装全部业务模块，打包为 lemon-ecom.jar；集成测试
│   └── src/main                LemonErpApplication、application.yml / -dev / -prod；db/upgrade 数据库升级脚本
├── lemon-mp                    微信小程序（uni-app + Vue 3），见「小程序」与 lemon-mp/README.md
├── lemon-web                   前端（Vite + Vue 3 + Ant Design Vue）
│   └── src
│       ├── api/<模块>/*.js              接口
│       ├── views/<模块>/<页面>/index.vue 页面（菜单的组件路径即相对 views 的路径；进销存报表在 views/jxc，移动作业在 views/mobile）
│       ├── components                  TableToolbar、SearchForm、FormDrawer、SubPage（子页）、DictTag 等通用组件，以及各业务模块的单据表单与详情（components/ecom、scm、wms、fin、jxc ...）
│       ├── composables                 useTable、useColumns、useFormDrawer、useDict、useAction、useLineItems、useRemoteOptions
│       ├── layout                      后台布局（四种布局、侧边栏、顶部菜单、模块栏、多标签页、界面设置抽屉）；移动作业的移动端布局
│       ├── locales                     语言包（zh-CN / en-US，按模块拆分）
│       └── router / store / directives / utils / constants
├── docker                      Dockerfile、docker-compose 与镜像构建脚本
├── docs                        开发文档、平台对接与联调清单、升级说明
└── sql
    └── init.sql                建表 + 初始数据（MySQL，H2 兼容）
```

模块依赖（只允许单向）：`lemon-admin → lemon-modules/* → lemon-framework → lemon-common`。业务模块之间按实际引用声明依赖：`wms ← scm ← fin ← ecom`，`system ← monitor ← dashboard`，`workflow`、`ai` 只依赖 framework。

跨模块访问数据：Java 代码只注入本模块的 Mapper，读写其他模块的表一律调用所属模块 Service 提供的方法（例如电商模块出库时调用 `ScmTradeDocService.create` 生成销售出库单、头程货件调用 `WmsStockDocService.createConfirmed` 生成在途调拨单、平台结算调用 `FinSettlementService.create` 生成收款单），上游需要的能力由 framework 定义接口、所属模块实现（例如电商取汇率用 `framework/finance/ExchangeRateProvider`，由财务模块实现；校验负责人用 `framework/org/UserLookup`，由系统模块实现）。mapper XML 中跨模块的只读 JOIN（报表、看板、首页统计）允许保留，写操作必须经过所属模块的 Service。


## 新增一个业务模块

以「订单」模块 `order` 为例：

1. **后端**：新建模块 `lemon-modules/lemon-order`。
   - `settings.gradle` 的模块清单里加 `'order'`；`lemon-order/build.gradle` 应用 `id 'lemon.java-conventions'`，依赖 `api project(':lemon-framework')`（需要其他业务模块时再加对应的 `project(...)`，不能形成循环）；`lemon-admin/build.gradle` 里加 `implementation project(':lemon-modules:lemon-order')`。
   - 代码放在 `src/main/java/com/lemon/erp/modules/order/{controller,service,mapper,entity,dto}`。实体继承 `common.base.BaseEntity`，Mapper 继承 `BaseMapper`，会被 `@MapperScan("com.lemon.erp.modules.*.mapper")` 自动扫描。
   - 自定义 SQL 写在本模块的 `src/main/resources/mapper/order/*.xml`。
   - 新增了缓存前缀时，在 `CacheMonitorService.CACHES` 里登记，才会出现在「缓存监控」中。
   - 接口加 `@PreAuthorize("@ss.hasPerm('order:xxx:list')")`，增删改接口加 `@OperLog`。
   - 新增接口用 `@Validated(Create.class)`，修改用 `@Validated(Update.class)`。
2. **前端**：新建 `lemon-web/src/api/order/*.js` 和 `lemon-web/src/views/order/xxx/index.vue`。
   - 列表页参照 `views/system/user/index.vue`：根元素加 `class="table-page"`，表格卡片加 `table-card`，表格 `:scroll="{ x: ..., y: '100%' }"`，即可获得固定表头、只有表格滚动的效果。
   - 列宽：`useColumns(columns, 存储键)` 返回的 `scrollX`（显示中的列宽合计，有勾选列时 + 32）作为 `scroll.x`，不要写死数字。列宽按内容设置（单号、日期、金额不折行、不被截断），**不靠收窄列宽、合并字段、默认隐藏列来避免横向滚动或固定列遮挡**：所有列默认显示，一列只放一项信息（往来单位的编码与名称、订单 / 交货日期这类本来就成对的信息除外），宽度不够时表格横向滚动；用户可以在「列设置」中自己隐藏列（偏好按存储键保存，「重置」显示全部列）。字典标签列在列定义中写 `dict: 字典类型`（导出时也按它输出字典名称），`useColumns` 按当前语言最长的标签自动加宽、较长的标签只在单词之间换行；所有列的宽度至少放得下单行表头；单元格中随语言变化较大的说明文字（`.sub-text`）用 `subTextWidth(最小宽度, t('xxx', { 典型参数 }))` 按当前语言测量列宽（`components/common/tableActions.js`）。
   - **操作列**统一用 `<TableActions :actions="rowActions(record)" />`（`components/common/TableActions.vue`），列定义用 `actionColumn(图标数, [单独出现时的文字])`（`components/common/tableActions.js`，右侧固定、右对齐，宽度按图标数和当前语言计算）。每个操作 `{ type 或 key / label / icon, onClick, perm, show, disabled, loading, danger, tip, confirm, more, slot }`：`type` 取常用操作（`view` / `edit` / `delete` / `print` / `copy` / `audit` / `submit` / `confirm` / `reverse` 等，见 `ACTION_TYPES`）决定默认图标、文字和红色；`perm` 代替 `v-perm`，`show` 代替 `v-if`，不可见的操作不占位；`confirm` 为标题或 `{ title, description, okType }`（直接显示的用气泡确认，「更多」中的用确认框）；需要包一层自定义弹出组件（如收货日期确认）时写 `slot`，在插槽中用 `<TableActionButton :action :text />` 渲染按钮。显示规则：
     - 操作显示为图标按钮，悬停显示文字，图标之间用竖线分隔；一行只有一个操作时显示「图标 + 文字」。
     - 直接显示：查看、编辑、删除，以及单据按状态出现的主操作（审核、确认、提交、入库 / 出库、收货、冲销、发布等，用 `type` 或给出图标）；资料、日志、历史、附件、调整部门、重置密码、复制、设为默认、维护子项等不常用操作写 `more: true`，放进「更多」（三个点）下拉。
     - 顺序：查看 → 编辑 → 主操作 → 删除 → 更多。每行直接显示的图标（含「更多」）不超过 4 个，超过时组件把后面的操作移进「更多」；「更多」中只有一个操作且放得下时直接显示。
     - `actionColumn` 的图标数为一行中最多同时出现的图标数（按状态互斥的操作只算一个，含「更多」）；某些行可能只剩一个操作时把它的文字放进第二个参数，保证「图标 + 文字」放得下。
   - 查询条件放在 `<SearchForm>` 中，每个 `a-form-item` 一格，超过 3 个时可展开；收起时 1200 宽及以上条件与「查询」「重置」排在同一行（条件平分剩余宽度），日期范围等较宽的条件在 `a-form-item` 上写 `data-wide`（按两倍宽度分配），放在前 3 个时尤其需要。
   - 状态、类型等用字典：`const dict = useDict('sys_common_status')` + `<DictTag>`。
   - 新增 / 编辑表单用 `useFormDrawer` + `<FormDrawer>`：自带加载详情、校验、保存、未保存修改的关闭确认、Ctrl/⌘ + Enter 保存。
   - 切换对象、往来单位后的加载用 `useLatest`，只采用最后一次请求；表头、明细都读完再一起写入页面状态，加载完成前不能保存。「搜索后自动选中」算同一次操作，手工选择后旧搜索作废；换来源时重新带出仓库等默认值，不能只在字段为空时赋值。`useFormDrawer` 只采用最后一次打开的数据，`fetch` 中改了其他状态的自行用 `useLatest` 判断。`useTable` 刷新后只保留当前页仍在的勾选，行标识不是 `id` 的传 `rowKey`。小程序列表 `usePaged` 首屏失败时清空并从第 1 页重试；包装换算率用页面级的 `useUnits`，保存前重新读取比对；以精确的基本数量为准，不用舍入后的包装数再换算。
   - 单条操作（删除、审核、关闭等）用 `useAction(api, { confirm, successKey, reload })`：返回的函数参数原样传给接口，依次执行（可选的确认框）→ 调接口 → 提示成功 → 刷新，直接写在 `@confirm` / `@click` 上；`confirm` 为标题、`Modal.confirm` 参数或按参数返回它们的函数，`successKey` 为消息键或 `(结果, ...参数) => 文字`，`reload` 写成 `() => load()`（声明在 `useTable` 之前也不会出错）。
   - **选择资料的下拉**：可能上千条的资料用远程搜索组件，不要一次性加载全部再在前端过滤：客户 / 供应商 `PartnerSelect`、物料 `MaterialSelect`（支持扫码）、用户 `UserSelect` / `IdentityUserSelect`、店铺 `components/ecom/StoreSelect`、物流渠道 `ChannelSelect`；其他资料用通用的 `components/common/RemoteSelect.vue`（`fetch({ keyword, current, size })` 返回数组或 `{ records, total }`、`fetchByIds`、`toLabel`、`multiple`、`pinned` 置顶记录）或组合式函数 `useRemoteOptions`。打开时取第一页（20 条），输入时防抖 300ms 搜索，滚动到底部加载下一页并提示「滚动加载更多，或输入编码、名称、拼音首字母查找」；已选值优先用表单数据带的名称（`label`），没有时组件按 ID 取名称（`xxxByIds`，`utils/batchByIds.js` 把同一时刻多行的请求合并为一次），不依赖把全部数据加载到前端。小程序的搜索弹层 `pkg-wms/components/SearchSheet.vue` 同样输入防抖搜索、上拉加载下一页（`has-more` + `@more`）。
   - 单据明细行用 `useLineItems(() => form.value.items, { newRow })`（`addRow`、`removeRow`、`withKey` / `lineKey` 生成行 key、`total(字段或函数)` 合计、`itemName` 校验路径）+ `<LineItemsTable :items :columns>`（`components/common`，行 key 为 `key`，`#cell` 插槽同 `bodyCell`，`action` 列默认是删除按钮，`min-rows`、`confirm-remove` 控制能否删除、是否确认），示例 `TradeDocForm`、`CheckForm`、`fin/claim`。
   - 金额、数量的显示和舍入用 `utils/number.js`：`money`（千分位 2 位，空值 `-`）、`moneyOrBlank`、`price`（2～4 位）、`qty`（最多 4 位）、`num`、`round2` / `round4`、`sumBy`，与后端 `Decimals` 的精度一致；不要在页面里再写 `toLocaleString` / `Math.round(x * 100) / 100`。
   - 页面超过 500 行时，把弹窗、标签页、表单拆成同目录下的子组件（如 `views/ecom/listing/ListingForm.vue`、`ListingMapModal.vue`），子组件通过 `defineExpose({ open })` 打开、事件通知页面刷新。
   - **抽屉还是子页**：字段少的简单资料（仓库、库位、店铺、物流渠道等）用抽屉；有明细行、字段多的单据表单加 `<FormDrawer page>`，详情页用 `<SubPage>`（用法同 `a-drawer`：`open` / `title` / `@close`，插槽 `extra`、`footer`）。子页占满内容区、覆盖在列表之上，返回后列表的筛选、分页、滚动位置不变；从详情点「编辑」时编辑子页叠在详情上，保存后回到详情并刷新（详情组件 `defineExpose({ reload })`）。
   - 需要按部门隔离的数据：表里加 `dept_id`、`create_by`，查询方法加 `@DataPermission`。
   - 新建的表加 `tenant_id`（见「SaaS 多租户」），新租户需要的基础数据实现 `TenantInitializer`。
3. **配置权限**：在「菜单管理」里新增目录、菜单（组件路径填 `order/xxx/index`）和按钮权限，再到「角色管理」里分配给角色。

## 微信交流群

用微信扫码加入柠檬ERP 交流群，交流跨境电商 ERP 的部署和使用经验。若二维码已过期，可添加微信 **ZHZYM23** 联系入群。

<img src="wechat-group.png" width="311" alt="柠檬ERP 微信交流群二维码" />
