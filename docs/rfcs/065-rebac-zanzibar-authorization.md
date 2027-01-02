# RFC-065: 基于 Google Zanzibar 的自研分布式 ReBAC 授权架构

- **Status**: Accepted (v2 — 已吸收对抗性评审 14 项修订，待启动 Phase 1 编码)
- **Created**: 2027-01-01
- **Updated**: 2027-01-02
- **Revision**: v2
- **Author**: MateCloud Team
- **Wave**: 12
- **Dependencies**: RFC-002 (mate-common), RFC-004 (mate-cache-starter / mate-sa-token-starter), RFC-006 (mate-gateway), RFC-011 (mate-security-starter / `@DataPermission`), RFC-012 (mate-tenant-starter), RFC-021 (mate-mq-starter), RFC-045 (mate-monolith dual-mode), RFC-049 (mate-system consolidation), RFC-064 (gateway-downstream-signature)
- **核心选型约束**: **纯自研内置引擎，不引入外部授权中间件（不部署 OpenFGA / SpiceDB / Keto）**，100% 复用 MateCloud 现有 MySQL 8 + Redis/Redisson + Caffeine + Dubbo + RabbitMQ，同时原生支持微服务与 `mate-monolith` 单体双模。

---

## 0. 一句话目标

在零新增中间件前提下，为 MateCloud 补齐基于 Google Zanzibar 模型的细粒度关系访问控制（ReBAC）内核、声明式 Starter、签名 Zookie 与双水位缓存一致性保障，以及基于 JSqlParser 的安全列表过滤能力，解决跨组织协作、层级继承、多主体（User / Agent / Dept / Group）资源共享与权限治理问题。

---

## 1. 背景、现状盘点与痛点

### 1.1 现有授权与分布式底座

MateCloud 目前已经具备较完整的认证、粗粒度 RBAC 与静态数据权限能力，以及可直接复用的分布式基础设施：

| 能力域 | 现有实现 | 关键类 / 文件 |
|--------|---------|--------------|
| **功能级 RBAC** | `User → Role → Menu/Perm`；登录时由 `mate-auth` 经 Dubbo（或单体 `local`）查库写入 Redis Set，网关与业务服务通过 Sa-Token 读取 | `SaTokenIssuer`、`RedisStpInterface`、`StpUserInterfaceImpl`、`SaTokenGatewayConfig`、`DynamicStrategyFactory`、`PermissionDomainServiceImpl` |
| **静态行级数据权限** | `@DataPermission` + MyBatis Plus SQL 改写，支持 `ALL / DEPT / DEPT_AND_CHILD / SELF / CUSTOM` 5 种枚举，依赖 `mate_dept.ancestors` 拼接条件 | `DataScope`、`DataScopeAspect`、`DataScopeInterceptor`、`DataScopeSessionInterceptor` |
| **网关可信身份透传** | 网关入口剥离外部伪造头后注入 `X-User-Id / X-User-Name / X-Tenant-Id / X-Dept-Id / X-Workspace-Id / X-Roles / X-Data-Scope`，并附带 HMAC-SHA256 签名防绕过（RFC-064） | `AuthHeaders`、`HeaderRelayFilter`、`SecurityHeaderFilter`、`GatewaySignature` |
| **多租户与双模 RPC** | Dubbo Provider/Consumer 自动透传 `tenantId` 并支持数据源路由；`mate-monolith` 通过 `mate.rpc.mode=local` 切换进程内调用 | `TenantContext`、`TenantDubboProviderFilter`、`MateTenantLineHandler`、`LocalRolePermissionResolver` |
| **二级缓存与事件总线** | Caffeine L1 + Redis L2 + Redisson `RTopic` 广播 L1 失效；RabbitMQ 领域事件发布 | `CompositeCache`、`CacheSyncBroadcaster`、`EventPublisher` |

> **现状关键前提（对抗性评审 P0-4）**：`mate-defaults.yml` 中默认 `mate.tenant.enabled: false`，且 `include-tables` 白名单仅包含 `mate_user / mate_admin / mate_role`；同时 `SaTokenIssuer` 默认 `tenantId = "1"`，而 `AgentAuthContext` 与 `V1.0.12__agent_projects.sql` 默认 `tenant_id = '0'`。因此本 RFC 的租户隔离采用**显式必填 `tenant_id` 参数**，不依赖默认关闭的 `MateTenantLineHandler`，并在 Phase 2 试点前统一默认租户口径。

### 1.2 业务侧已暴露的碎片化痛点（以 `mate-agent` 为例）

1. **项目成员模型已建但未闭环**：`mate-agent` 已定义 `ProjectMemberEntity`（`projectId`, `memberType=USER|AGENT`, `memberRef`, `role=OWNER|MAINTAINER|VIEWER`），但 `AgentProjectCommandService` 的 `mustReadable` / `mustOwn` 目前仅校验 `tenantId`，未校验成员关系与角色等级。
2. **全租户拉库 + 内存过滤**：`ConnectorCommandService` 查询连接器列表时先拉取全租户记录，再在内存调用 `ConnectorInstanceAggregate#canBeAccessedBy(userId, groupIds, isAdmin)` 过滤，数据量增长后存在性能与分页失真问题。
3. **共享语义割裂**：`SkillPackage`、`AgentProfile` 使用枚举 `ResourceShareScope(PRIVATE/TENANT/GLOBAL)`，`TaskShare` 另建分享表，无法统一表达 `tenant → workspace → project → task/connector` 的层级继承关系，也无法统一回答“某用户或 Agent 有权访问哪些对象”。
4. **后台无 HTTP 请求默认提权**：`AgentAuthContext#isAdmin()` 在 `HttpServletRequest == null` 时默认返回 `true`，在定时任务、MQ 消费与异步子任务中存在过度授权隐患。

### 1.3 RBAC vs `@DataPermission` vs 自研 ReBAC 边界对比

三者**互补共存**，而非互相替代：

| 维度 | Sa-Token RBAC | `@DataPermission` | 自研 ReBAC（本 RFC） |
|------|--------------|-------------------|---------------------|
| **回答的问题** | “能不能访问该模块/按钮？” | “按组织树看哪几行后台数据？” | “某主体对**具体某资源实例**有没有某关系/动作权限？” |
| **关系表达** | `User → Role → Perm`（扁平） | 固定 5 档（依赖 `mate_dept.ancestors`） | 任意图关系（直接授权、间接 Userset、父子继承、并/交/差） |
| **主体类型** | 仅登录用户 | 仅登录用户 | `user`、`agent`、`dept#member`、`group#member` 等多主体 |
| **典型场景** | 菜单路由、导出按钮、管理接口 | `mate_admin` 等传统组织管理表 | 项目协作、连接器共享、知识库/文档 ACL、跨部门授权 |
| **一致性保证** | Redis 会话 TTL / 登录刷新 | Session 缓存 `dataScope` | **HMAC 签名 Zookie + 双水位版本缓存**（防撤权后旧缓存越权） |
| **执行位置** | 网关 + 业务服务注解 | 业务服务 SQL 拦截器 | 业务服务 `@RebacCheck` / `RebacTemplate` / JSqlParser 列表过滤 |

---

## 2. 设计目标与非目标

### 2.1 设计目标（Goals）

- **G1 零新中间件自研**：不部署 OpenFGA / SpiceDB / Keto，仅依赖现有 MySQL 8 + Redis/Redisson + Caffeine + Dubbo + RabbitMQ。
- **G2 严格 DDD 四层隔离**：`vip.mate.system.authz.domain` 下的 DSL 解析器、AST、校验器与图求值引擎**零 Spring / MyBatis 依赖**，可纯内存单测。
- **G3 微服务 + 单体双模**：一套 Starter 契约，微服务走 Dubbo `IRpcAuthzService`，`mate-monolith`（`mate.rpc.mode=local`）进程内直调，业务代码零改动。
- **G4 严格 Zookie 一致性保证**：通过租户级行锁序列消除 MVCC 提交乱序，配合 HMAC 签名 Zookie 防止撤权后脏缓存越权（New Enemy Problem）及伪造 Zookie 穿透 DoS。
- **G5 租户强隔离**：`IRpcAuthzService` **不标注** `@CrossTenantRpc`，且所有 DAO 查询与入口显式校验并绑定 `tenant_id`，不依赖默认关闭的租户插件，缺失/非法一律 fail-closed。
- **G6 工程级防雪崩**：双水位缓存隔离写放大、图环检测、最大递归深度 / 节点数 / 扫描元组数三重预算、Singleflight 热点合并、类 Leopard 轻量组织/组闭包缓存。
- **G7 平滑演进**：与现有 Sa-Token RBAC、`@DataPermission` 零破坏共存，首批在 `mate-agent` 试点落地。

### 2.2 非目标（Non-Goals）

- **N1** Phase 1–3 不在 `mate-gateway` 执行细粒度 ReBAC（网关仅负责认证、HMAC 签名头透传与粗粒度路径/菜单 RBAC）。
- **N2** 不在本 RFC 中接入外部授权引擎（OpenFGA / SpiceDB），仅保留 `AuthzEnginePort` SPI 接口以备远期超大规模演进。
- **N3** 不建设独立的分布式全图内存索引集群（如 Google 原版 Leopard 服务），而是在租户内通过 Redis 倒排闭包缓存覆盖 95% 多跳组织/用户组场景。
- **N4** Phase 1 不强制迁移 `mate-system` 现有 `@DataPermission` 用户/角色/菜单管理查询。

---

## 3. 总体架构与模块部署拓扑

```text
                       ┌──────────────────────────────────────┐
                       │     mate-gateway (WebFlux :9010)     │
                       │  认证 + HMAC 签名头透传 + 粗粒度 RBAC  │
                       │  (不执行细粒度 ReBAC，透传 Zookie 头)  │
                       └──────────────────┬───────────────────┘
                                          │ X-User-Id / X-Tenant-Id / X-Workspace-Id ...
                                          │ X-Authz-Zookie (HMAC 签名的非身份控制头)
                                          ▼
        ┌──────────────────────────────────────────────────────────────────┐
        │   各业务微服务 (mate-agent / mate-order / mate-system ...)        │
        │   引入 mate-starters-contrib/mate-rebac-starter:                  │
        │     • @RebacCheck (AOP + SpEL 方法级鉴权)                         │
        │     • RebacTemplate (check/require/batchCheck/grant/revoke/list) │
        │     • RebacContext (显式 runAs + TaskDecorator 异步上下文传递)     │
        │     • @RebacListFilter (JSqlParser AST, @Order(25))              │
        └───────────────┬──────────────────────────────────┬───────────────┘
                        │ Dubbo (fastjson2) / Local (单体)  │ RabbitMQ 领域事件
                        ▼                                  ▼
        ┌──────────────────────────────────────────────────────────────────┐
        │   mate-system 内独立 DDD 子域: vip.mate.system.authz              │
        │     • trigger:    RpcAuthzServiceImpl / AuthzController / Event  │
        │     • application: AuthzCommandService / AuthzQueryService       │
        │     • domain:     DSL 解析编译 + Check/Expand/ListObjects 内核    │
        │     • infrastructure: MySQL(3表+序列行表) + L1 Caffeine + L2 Redis│
        │                       + Redisson RTopic 双水位广播 + Singleflight │
        │     • SPI:        AuthzEnginePort (默认 BuiltinZanzibarEngine)    │
        └──────────────────────────────────────────────────────────────────┘
```

### 3.1 关键架构决策 ADR-1：先落 `mate-system` 子域，而非立刻新建 `mate-biz/mate-authz` 服务

- **决策**：Phase 1–3 将 ReBAC 引擎实现为 `mate-biz/mate-system` 下的独立有界上下文子域 `vip.mate.system.authz`（与 `vip.mate.system.admin`、`vip.mate.system.tenant` 同构）。
- **理由**：
  1. 对齐 RFC-049（5→4 微服务收口）的精简运维理念，避免新增一套 JVM / Nacos / Docker / 端口配置；
  2. 直接复用 `mate-system` 的 Flyway 迁移链路（`V1.0.4__rebac_authz_schema.sql`）与组织树数据源（`mate_dept` / `mate_admin`）；
  3. 严格通过 `IRpcAuthzService`（`RpcConstants.GROUP_AUTHZ = "authz"`）暴露边界，禁止其他模块直接引用 `vip.mate.system.authz` 内部 DAO/PO。未来若授权 QPS 达到需要独立扩缩容的量级，可整包迁移为 `mate-biz/mate-authz`，调用方零改动。

### 3.2 模块清单与序列化/双模约束

| 模块路径 | 包名 / 产物 | 职责与关键约束 |
|---------|------------|--------------|
| `mate-common/mate-base` | `vip.mate.base.authz` | 纯 JDK 不可变值对象：`ObjectRef`、`SubjectRef`、`RelationTuple`、`Zookie`、`ConsistencyLevel`；在 `AuthHeaders` 新增 `AUTHZ_ZOOKIE = "X-Authz-Zookie"`（**不加入 `AuthHeaders.ALL`**，避免破坏 `GatewaySignature` 签名 canonical 顺序，仅与 `TRACE_ID` 同级透传） |
| `mate-common/mate-api` | `vip.mate.api.authz` | Dubbo RPC 契约 `IRpcAuthzService` 及请求/响应 DTO；在 `RpcConstants` 新增 `GROUP_AUTHZ = "authz"`。<br>**序列化约束（P1-5）**：因 `mate-defaults.yml` 中 Dubbo Triple 默认 `serialization: fastjson2`，`mate-api` 中所有跨 RPC 传输 DTO（`CheckRequest`、`BatchCheckRequest`、`WriteTuplesRequest`、`ListObjectsRequest`、`ExpandResponse` / `UsersetTreeNode` 等）**一律使用带无参构造函数的扁平 POJO + `Serializable` + 显式枚举字段，禁止 `record` 与 `sealed interface` 接口多态**；`domain/` 内部 AST 继续使用 Java 21 `record + sealed interface`。 |
| `mate-starters-contrib/mate-rebac-starter` | `vip.mate.starter.rebac` | 轻量客户端 Starter：`@RebacCheck`、`RebacCheckAspect`、`RebacTemplate`、`RebacContext`、`RebacContextTaskDecorator`、`RebacSubjectResolver`、`RebacClientPort`、`DubboRebacClientAdapter`、`LocalRebacClientAdapter`、`@RebacListFilter`、`RebacListFilterInterceptor`、`RebacPageFetcher`、`RebacAutoConfiguration`。<br>**双模隔离约束（P2-3）**：`DubboRebacClientAdapter` 必须标注 `@ConditionalOnProperty(name = "mate.rpc.mode", havingValue = "dubbo", matchIfMissing = true)`，`LocalRebacClientAdapter` 标注 `@ConditionalOnProperty(name = "mate.rpc.mode", havingValue = "local")`，防止 `mate-monolith` 扫描 `vip.mate` 时误初始化 Dubbo Consumer。 |
| `mate-biz/mate-system` | `vip.mate.system.authz` | 严格 DDD 4 层：`trigger/{controller,rpc,event}`、`application/{command,query,convertor}`、`domain/{model,dsl,evaluator,adapter,service}`、`infrastructure/{adapter,cache,dao,config}`、`types/{exception,constant}` |
| `mate-monolith` | 自动装配 | 当 `mate.rpc.mode=local` 时装配 `LocalRebacClientAdapter`，进程内直调 `AuthzApplicationService`（与 `LocalRolePermissionResolver` 同构） |

---

## 4. 核心数据模型与 MySQL Schema

Flyway 迁移文件：`mate-biz/mate-system/src/main/resources/db/migration/V1.0.4__rebac_authz_schema.sql`。
规范：MySQL 8 / InnoDB / `utf8mb4_0900_ai_ci` / 无物理外键 / `id varchar(64)`。

> **显式 `tenant_id` 强隔离约束（P0-4）**：`mate_authz_*` **显式不加入** `MateTenantLineHandler` 白名单（默认 `mate.tenant.enabled=false` 下白名单也不生效）。**所有 DAO Mapper SQL 必须将 `tenant_id` 作为显式必填参数写在 `WHERE` / `INSERT` 中**，确保在 `COLUMN` 关闭或开启时均 100% 强制租户隔离；在 `DATASOURCE` 模式下则自然叠加动态数据源路由。

```sql
-- =============================================================================
-- V1.0.4 — 自研 ReBAC (Zanzibar 风格) 授权引擎表结构 (v2)
-- =============================================================================

-- 1. 租户单调版本序列行表 (根治 AUTO_INCREMENT 分配序 ≠ MVCC 提交序导致的脏缓存)
CREATE TABLE `mate_authz_tenant_seq` (
  `tenant_id` varchar(32) NOT NULL COMMENT '租户ID',
  `global_revision` bigint unsigned NOT NULL DEFAULT 0 COMMENT '租户内全局单调递增修订号',
  `org_revision` bigint unsigned NOT NULL DEFAULT 0 COMMENT '租户内组织/容器/模型级修订号',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ReBAC 租户单调版本序列(行锁防 MVCC 提交乱序)';

-- 2. 租户授权模型版本表
CREATE TABLE `mate_authz_model` (
  `id` varchar(64) NOT NULL,
  `tenant_id` varchar(32) NOT NULL DEFAULT '1' COMMENT '租户ID',
  `model_version` varchar(32) NOT NULL COMMENT '模型版本号(如 v1, v2 或时间戳)',
  `dsl_text` mediumtext NOT NULL COMMENT 'Namespace DSL 原始文本',
  `compiled_ast_json` mediumtext NOT NULL COMMENT '预编译后的不可变 AST JSON',
  `status` varchar(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态: DRAFT / ACTIVE / ARCHIVED',
  `remark` varchar(255) DEFAULT NULL COMMENT '变更说明',
  `created_by` varchar(64) DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tenant_ver` (`tenant_id`, `model_version`),
  KEY `idx_tenant_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ReBAC 授权模型版本表';

-- 3. 关系三元组主表
-- 关键约束: subject_relation 禁止 NULL，无关系时存空串 ''，确保联合唯一索引 uk_tuple 生效防重复写入
CREATE TABLE `mate_authz_tuple` (
  `id` varchar(64) NOT NULL,
  `tenant_id` varchar(32) NOT NULL DEFAULT '1' COMMENT '租户ID',
  `object_type` varchar(64) NOT NULL COMMENT '资源类型(如 project / connector / dept)',
  `object_id` varchar(128) NOT NULL COMMENT '资源ID',
  `relation` varchar(64) NOT NULL COMMENT '关系名(如 owner / viewer / workspace / parent)',
  `subject_type` varchar(64) NOT NULL COMMENT '主体类型(如 user / agent / dept / group)',
  `subject_id` varchar(128) NOT NULL COMMENT '主体ID(通配时为 *)',
  `subject_relation` varchar(64) NOT NULL DEFAULT '' COMMENT 'Userset 关系(如 member)，直接主体为空串',
  `condition_name` varchar(64) DEFAULT NULL COMMENT '可选条件名(白名单纯函数)',
  `condition_context_json` json DEFAULT NULL COMMENT '可选条件参数 JSON',
  `created_revision` bigint unsigned NOT NULL DEFAULT 0 COMMENT '写入时的租户 revision',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tuple` (`tenant_id`, `object_type`, `object_id`, `relation`, `subject_type`, `subject_id`, `subject_relation`),
  KEY `idx_obj_rel` (`tenant_id`, `object_type`, `object_id`, `relation`),
  KEY `idx_sub_obj` (`tenant_id`, `subject_type`, `subject_id`, `subject_relation`, `object_type`, `relation`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ReBAC 关系三元组表';

-- 4. 租户内单调 Revision 流水与授权审计表 (revision 由 mate_authz_tenant_seq 行锁分配)
CREATE TABLE `mate_authz_changelog` (
  `id` varchar(64) NOT NULL,
  `tenant_id` varchar(32) NOT NULL DEFAULT '1' COMMENT '租户ID',
  `revision` bigint unsigned NOT NULL COMMENT '来自 mate_authz_tenant_seq 的租户内连续单调修订号',
  `op` varchar(16) NOT NULL COMMENT '操作类型: WRITE / DELETE',
  `object_type` varchar(64) NOT NULL,
  `object_id` varchar(128) NOT NULL,
  `relation` varchar(64) NOT NULL,
  `subject_type` varchar(64) NOT NULL,
  `subject_id` varchar(128) NOT NULL,
  `subject_relation` varchar(64) NOT NULL DEFAULT '',
  `condition_name` varchar(64) DEFAULT NULL,
  `operator_id` varchar(64) DEFAULT NULL COMMENT '操作人ID',
  `trace_id` varchar(64) DEFAULT NULL COMMENT '链路追踪ID',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_tenant_rev` (`tenant_id`, `revision`),
  KEY `idx_obj_rev` (`tenant_id`, `object_type`, `object_id`, `revision`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ReBAC 变更流水与审计表';
```

> **说明**：同一批 `writeTuples` 事务中的所有元组变更共享同一个新分配的 `revision`，因此 `mate_authz_changelog` 使用 `idx_tenant_rev (tenant_id, revision)`（非唯一索引）并记录每条变更明细。

### 4.1 业务库 Outbox 补偿表通用模板（ANSI / H2 兼容，P2-4）

各业务服务（如 `mate-agent`）测试环境使用 H2，因此业务侧 `mate_authz_outbox` 模板采用标准 ANSI SQL（避免 `COLLATE=utf8mb4_0900_ai_ci`、`unsigned`、`json`）：

```sql
CREATE TABLE IF NOT EXISTS mate_authz_outbox (
  id varchar(64) NOT NULL,
  tenant_id varchar(32) NOT NULL DEFAULT '1',
  biz_key varchar(128) NOT NULL,
  payload_json text NOT NULL,
  status varchar(16) NOT NULL DEFAULT 'PENDING',
  retry_count int NOT NULL DEFAULT 0,
  next_retry_at timestamp DEFAULT NULL,
  last_error varchar(512) DEFAULT NULL,
  created_at timestamp DEFAULT CURRENT_TIMESTAMP,
  updated_at timestamp DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id)
);

CREATE UNIQUE INDEX uk_authz_outbox_biz ON mate_authz_outbox (tenant_id, biz_key);
CREATE INDEX idx_authz_outbox_status ON mate_authz_outbox (status, next_retry_at);
```

### 4.2 索引设计说明

- **`uk_tuple`**：保证同租户下完全相同的元组幂等写入、避免脏重复数据；同时覆盖 `Direct` 精确点查。
- **`idx_obj_rel`**：覆盖 `Check`、`Expand`、TTU（`viewer from workspace`）按 `(object_type, object_id, relation)` 展开出边。
- **`idx_sub_obj`**：覆盖 `ListObjects` 从 `(subject_type, subject_id, subject_relation)` 逆推候选对象。

### 4.3 租户行锁序列化写入与 Zookie HMAC 签名规范（P0-1、P0-2）

1. **串行分配 `revision`（消除 MVCC 提交乱序）**：
   每次 `writeTuples` 在本地 DB 事务内执行：
   ```sql
   INSERT IGNORE INTO mate_authz_tenant_seq (tenant_id, global_revision, org_revision) VALUES (?, 0, 0);
   SELECT global_revision, org_revision FROM mate_authz_tenant_seq WHERE tenant_id = ? FOR UPDATE;
   -- 计算 newRev = global_revision + 1；若本批含容器类型(tenant/dept/group/workspace)或模型变更，newOrgRev = newRev
   UPDATE mate_authz_tenant_seq SET global_revision = ?, org_revision = ? WHERE tenant_id = ?;
   ```
   同租户写严格按 `revision` 顺序提交（授权写低频、不同租户互不阻塞），从根本上消灭“101 先于 100 提交导致 100 的撤权被永远掩盖”。

2. **HMAC-SHA256 签名 Zookie（封堵伪造穿透 DoS）**：
   - 编码格式：`Base64Url("v1:" + tenantShortHash + ":" + revision + ":" + hmac16)`；
   - `hmac16` 为 `HmacSHA256(zookieSecret, "v1:" + tenantShortHash + ":" + revision)` 取前 16 字节的 Base64Url；
   - 密钥配置：`mate.rebac.zookie-secret`（默认回退 `${mate.gateway.internal.secret}`，复用 RFC-064 密钥管理）；
   - 校验必须使用 `MessageDigest.isEqual` 常量时间比较；验签失败或 `tenantShortHash` 与当前上下文租户不匹配直接抛出 `SECA103`；
   - **上限兜底**：验签通过但 `reqRev > redisGlobalRev` 时，查一次 `mate_authz_tenant_seq.global_revision`；若 `reqRev > dbGlobalRev` 直接判非法/伪造并返回 `SECA103`，绝不穿透打垮数据库。

---

## 5. Namespace DSL 语法与纯领域求值引擎

### 5.1 DSL 语法规范（精简 EBNF）

```ebnf
schema       := "schema" "1.0" type_def+
type_def     := "type" IDENT ( "relations" relation_def+ )?
relation_def := "define" IDENT ":" expr
expr         := union_expr
union_expr   := inter_expr ( "or" inter_expr )*
inter_expr   := excl_expr  ( "and" excl_expr )*
excl_expr    := term       ( "but" "not" term )*
term         := direct_types | ttu_expr | IDENT | "(" expr ")"
direct_types := "[" type_ref ( "," type_ref )* "]"
type_ref     := IDENT ( "#" IDENT | ":*" )? ( "with" IDENT )?
ttu_expr     := IDENT "from" IDENT
```

### 5.2 结合 `mate-system` + `mate-agent` 的示例模型

```text
schema 1.0

type user
type agent

type tenant
  relations
    define admin: [user]
    define member: [user] or admin

type dept
  relations
    define parent: [dept]
    define manager: [user]
    define member: [user] or manager or member from parent

type group
  relations
    define owner: [user]
    define member: [user, dept#member] or owner

type workspace
  relations
    define tenant: [tenant]
    define admin: [user] or admin from tenant
    define member: [user, dept#member, group#member] or admin

type project
  relations
    define workspace: [workspace]
    define owner: [user] or admin from workspace
    define maintainer: [user, agent] or owner
    define viewer: [user, agent, dept#member, group#member] or maintainer or member from workspace
    define blocked: [user, agent]
    define can_read: viewer but not blocked
    define can_write: maintainer but not blocked
    define can_manage: owner but not blocked

type connector
  relations
    define workspace: [workspace]
    define owner: [user]
    define shared_with: [user, dept#member, group#member, workspace#member, user:* with not_expired]
    define can_use: owner or shared_with or admin from workspace
    define can_edit: owner or admin from workspace
```

> **说明**：`condition` 仅允许引擎预置的纯函数白名单（Phase 1 预置 `not_expired(now, expires_at)`，`now` 由服务端统一注入，不信任客户端传入时钟；后续预留 `ip_in_cidr`），**严禁引入 SpEL / Groovy / JS 等任意脚本执行引擎**，杜绝 RCE 风险。

### 5.3 AST 模型（`vip.mate.system.authz.domain.dsl`）

纯领域层使用 Java 21 `record` + `sealed interface` 建模不可变 AST：

- `AuthzSchema(String version, Map<String, TypeDefinition> types)`
- `TypeDefinition(String name, Map<String, RelationDefinition> relations)`
- `RelationDefinition(String name, RewriteExpr expr)`
- `DirectTypeConstraint(String subjectType, String subjectRelation, boolean wildcard, String conditionName)`
- `sealed interface RewriteExpr permits DirectExpr, ComputedUsersetExpr, TupleToUsersetExpr, UnionExpr, IntersectionExpr, ExclusionExpr`

### 5.4 静态编译校验器与模型激活兼容性预检（P2-4）

#### 5.4.1 `DslValidator`（编译期校验）
1. 引用的 `type` 与 `relation` 必须在 schema 中存在；
2. TTU 表达式 `r2 from r1`：`r1` 必须包含直接类型约束，且目标类型均须定义 `r2`；
3. 禁止无基线的零跳自循环（如 `define a: a`）；
4. 限制表达式嵌套深度（默认 ≤ 8）与单类型关系数量（默认 ≤ 64）。

#### 5.4.2 激活兼容性预检与回滚
- 激活新版 `mate_authz_model` 前，自动与当前 `ACTIVE` 版本对比：若新版删除了仍在 `mate_authz_tuple` 中存在存量数据的 `type` 或 `relation`，阻断激活并返回 `SECA104`（仅管理员显式传 `force=true` 可覆盖）；
- 支持按 `model_version` 一键回滚至历史版本，激活/回滚均在同一事务内推进 `mate_authz_tenant_seq.org_revision`，使旧模型缓存自然失效。

### 5.5 求值引擎（`vip.mate.system.authz.domain.evaluator`）

全部实现为纯领域服务（依赖抽象端口 `TupleQueryPort`，不依赖 Spring/MyBatis）：

1. **`CheckEvaluator`**
   - 返回不可变结果 `CheckEvalResult(boolean allowed, Instant validUntil, List<String> trace)`：
     - **动态条件与 `validUntil` 传播（P1-4）**：`CheckRequest` 携带可选 `Map<String, Object> context`；当求值依赖 `not_expired` 等时间条件时，将本次命中的最早过期时刻写入 `validUntil`（`AND`/`OR` 按逻辑传播：例如 `OR` 取让结果为 `true` 的分支中最晚过期时间，保守策略取当前命中路径的最早 `expiresAt`），供缓存层动态裁剪 TTL。
   - **求值算子**：
     - `DirectExpr`：先查精确匹配 `(obj, rel, sub)`；若允许 Userset（如 `dept#member`），先走 Leopard 闭包交集短路，未命中再展开 Userset 边递归 Check；若允许通配符 `subjectType:*`，检查通配元组及条件。
     - `ComputedUsersetExpr`：同对象切换关系名递归求值。
     - `TupleToUsersetExpr(tupleset, computed)`：查询 `(obj, tupleset, ?)` 得到的目标对象集合，优先通过**批量 `IN` 查询**一次性读取目标关系并递归求值。
     - `UnionExpr` / `IntersectionExpr` / `ExclusionExpr`：短路求值；`ExclusionExpr` 在 `base == false` 时直接剪枝。
   - **并发扇出默认关闭（P1-3）**：
     - 因 `mate-defaults.yml` 开启了虚拟线程，而 `TenantContext` 与 baomidou `DynamicDataSourceContextHolder` 均为普通 `ThreadLocal`，Phase 1 默认 `parallel-fanout-enabled: false`，优先采用**单次批量 `IN` 查询**替代多线程扇出，杜绝上下文丢失与 Druid 连接池死锁；
     - 若后续显式开启，必须捕获并恢复 `TenantContext` + `DynamicDataSourceContextHolder` + `MDC` 快照，且受节点级 `Semaphore(parallel-fanout-max-concurrency)`（默认 32）限流。
   - **三重安全护栏**：
     - `visited: Set<VisitKey>`（`objectType:objectId#relation`），遇环立即返回 `false`；
     - `maxDepth`（默认 `15`）、单次 Check `maxNodesVisited`（默认 `200`），超限抛出 `SECB103`。

2. **`BatchCheckEvaluator`**
   - 单次批次内共享请求级局部缓存（Request-scoped memoization），避免同批次对同一 `workspace#member` 等公共节点重复查库。

3. **`ExpandEvaluator`**
   - 返回结构化 `UsersetTree`（含 `DIRECT`、`UNION`、`INTERSECTION`、`EXCLUSION`、`TTU` 节点），用于回答“为什么某人拥有或缺失某权限”。

4. **`ListObjectsEvaluator`（含硬工作预算 P1-6）**
   - 双向策略保证 `and` / `but not` 语义准确：
     1. 按 `idx_sub_obj` 从主体（直接主体、Userset 闭包、通配符）逆推候选对象 ID；
     2. 结合模型反向关系边（如 `workspace → project`）逐跳收集候选集；
     3. 对候选集经 `CheckEvaluator`（共享局部 memoization）精确复验，确保 `blocked` 等排他规则 100% 准确；
   - **双预算硬限制**：输出上限 `limit`（默认 `1000`）与**最大扫描元组数预算 `maxTuplesScanned`（默认 `5000`）**，任一触顶立即中止遍历并返回 `truncated = true`，由调用方降级走分页 `batchCheck`。

---

## 6. 分布式一致性（Zookie）、双水位多级缓存与防热点设计

### 6.1 解决 New Enemy Problem 与伪造穿透 DoS

```text
场景 A（正常撤权后防新敌问题）：
  1. 管理员 A 将用户 B 移出项目 P（行锁序列分配 revision = 105，事务提交）
  2. 管理员 A 立刻更新项目 P 的机密内容，并将 HMAC 签名的 zookie(105) 随响应/业务记录返回
  3. 用户 B 携带 zookie(105) 访问项目 P，请求落到节点 2
  4. 节点 2 先做 HMAC 验签 + 租户哈希匹配，通过后比较 localObjRev / localOrgRev < 105
     → 拒绝命中旧缓存，刷新 Redis 最新水位（若仍落后则核验 dbGlobalRev 后直查主库）
     → 返回最新结果 DENY

场景 B（攻击者伪造超大 Zookie 穿透 DoS）：
  1. 攻击者伪造 X-Authz-Zookie: Base64("v1:hash:999999999999:fake")
  2. 网关透传至下游 → 引擎常量时间验签失败 → 直接拒绝返回 SECA103，零 DB/Redis 穿透
```

### 6.2 双水位版本号与两级缓存协议（P1-2、P0-1、P1-4）

为避免活跃大租户因单资源写频繁导致全租户缓存命中率崩盘，采用 **双水位版本号（`orgRev` + `objRev`）**：

Redis Key（遵循 `MateRedisKey` 命名规范）：
- `mate:authz:globalrev:{tenantId}`：租户全局最新 `revision`（兜底与上限校验，Lua `MAX` 单调更新）
- `mate:authz:orgrev:{tenantId}`：容器/组织/模型级水位（仅当修改 DSL 模型或 `container-types` 中的类型如 `tenant / dept / group / workspace` 时推进）
- `mate:authz:objrev:{tenantId}:{objectType}:{objectId}`：单资源对象水位（TTL `24h`；修改具体 `project:1001` 或 `connector:2002` 时仅推进该对象水位，**不影响同租户其余 99.99% 资源的缓存**）
- `mate:authz:chk:{tenantId}:{modelVer}:{orgRev}:{effectiveObjRev}:{hash}`：L2 Check 结果缓存（TTL 默认 `300s`）
- `mate:authz:subsets:{tenantId}:{subjectType}:{subjectId}`：类 Leopard 倒排 Userset 闭包缓存（TTL `600s`）

节点本地（L1 Caffeine）：
- `ConcurrentHashMap<String, AtomicLong> localOrgRev` / `localGlobalRev`
- 有界 `localObjRev` Caffeine 缓存（最大 `500,000` 条，TTL `24h`）；若某冷对象水位被驱逐，回退使用 `localGlobalRev`（保守安全无脏读）。
- Check L1 缓存：默认最大 `100,000` 条，TTL `30s`。

Redis 重启 / 丢失自愈：
- 当 `mate:authz:orgrev:{tenantId}` 或 `globalrev` 缺失（如 Redis 清空或重启）时，从 DB `mate_authz_tenant_seq` 加载 `global_revision` 并推高写入 `orgrev` 与 `globalrev`，使旧水位缓存自动失效，避免回退为 `0` 命中历史残留脏缓存。

跨节点同步：
- 复用 Redisson `RTopic` 模式（参考 `CacheSyncBroadcaster`，新增 Topic `mate:authz:rev-sync`）；
- `writeTuples` 事务**提交后**（`TransactionSynchronization#afterCommit`），用 Lua `MAX` 更新 Redis 水位，并广播 `(originInstanceId, tenantId, objectType, objectId, isContainer, newRev)`；各节点收到后 `accumulateAndGet(newRev, Math::max)` 推高本地对应水位。

读路径回填防旧写新护栏（P0-1 衍生竞态）：
- 缓存未命中准备查库前，记录 `snapshotOrgRev` 与 `snapshotObjRev`；
- 求值结束后回填 L1/L2 前**再次核对**当前 `localOrgRev == snapshotOrgRev && localObjRev == snapshotObjRev`；若期间水位已推进，则**仅返回本次结果，绝不回填缓存**。

时间条件 TTL 动态裁剪（P1-4）：
- 若 `CheckEvalResult.validUntil != null`，实际缓存 TTL 取 `min(defaultTtl, Duration.between(now, validUntil))`；若剩余有效期 `≤ 1s`，直接跳过写入缓存。

### 6.3 三种一致性级别行为矩阵

| `ConsistencyLevel` | 行为 | 适用场景 |
|-------------------|------|---------|
| `MINIMIZE_LATENCY` | 直接使用本节点 `localOrgRev` + `effectiveObjRev` 查 L1 → L2 → DB | 普通读、列表筛选、高频非敏感校验 |
| `AT_LEAST_AS_FRESH` | 1) 先验 HMAC 签名与租户匹配（失败 `SECA103`）；<br>2) 若 `localGlobalRev >= reqRev` 或目标对象/容器水位已满足则走缓存；<br>3) 否则刷新 Redis 水位；若 `reqRev > redisGlobalRev` 则查 DB `mate_authz_tenant_seq.global_revision` 核验上限（超界 `SECA103`，合法未同步则直查主库） | 资源刚授权/撤权/修改后的读取、防新敌问题 |
| `FULLY_CONSISTENT` | 跳过 L1/L2 Check 缓存，直接读主库求值 | 敏感管理操作、资金/删库/撤权二次确认 |

### 6.4 Singleflight 热点保护

在 `Check` 执行前通过节点内 `ConcurrentHashMap<CheckCacheKey, CompletableFuture<CheckEvalResult>>` 合并完全相同的并发未命中请求：首个请求负责图求值与回填缓存，并发跟随者共享其 `CompletableFuture` 结果，在 `finally` 中移除键，防止热门公共资源在水位推进瞬间击穿数据库。

### 6.5 类 Leopard 轻量闭包加速

绝大多数多跳遍历发生在 `user → dept → parent_dept` 与 `user → group`。当某关系允许 `dept#member` 或 `group#member` 时，引擎优先读取 `mate:authz:subsets:{tenantId}:{subjectType}:{subjectId}`（未命中时沿 `idx_sub_obj` 有界 BFS 构建并回填），将原本的多跳递归降维成**一次集合交集查询**。

---

## 7. Starter 接入、JSqlParser 列表过滤与非 HTTP 上下文

### 7.1 配置项（`mate-defaults.yml` / 服务 `application.yml`）

```yaml
mate:
  rebac:
    enabled: false                    # 默认关闭，按需开启
    mode: ${mate.rpc.mode:dubbo}      # dubbo | local
    default-consistency: MINIMIZE_LATENCY
    zookie-secret: ${MATE_REBAC_ZOOKIE_SECRET:${mate.gateway.internal.secret}}
    container-types:
      - tenant
      - dept
      - group
      - workspace
    max-depth: 15
    max-nodes-visited: 200
    list-objects-max-limit: 1000
    max-tuples-scanned: 5000
    parallel-fanout-enabled: false    # Phase 1 默认关闭，优先批量 IN 查询防 ThreadLocal 丢失与连接池死锁
    parallel-fanout-max-concurrency: 32
    fail-mode: FAIL_CLOSED            # RPC 异常或超时一律拒绝
    cache:
      l1-max-size: 100000
      l1-ttl-seconds: 30
      l2-ttl-seconds: 300
      obj-rev-l1-max-size: 500000
      obj-rev-ttl-seconds: 86400
      subsets-ttl-seconds: 600
```

### 7.2 声明式注解 `@RebacCheck`、`RebacTemplate` 与非 HTTP 上下文

```java
@RebacCheck(
    objectType = "project",
    objectId = "#id",
    relation = "can_write",
    // subject 省略时默认由 RebacSubjectResolver 解析当前登录主体 (如 user:{X-User-Id})
    // zookie 省略时自动读取请求头 X-Authz-Zookie
    consistency = ConsistencyLevel.AT_LEAST_AS_FRESH
)
public AgentProjectAggregate update(String id, CreateProjectCommand cmd) {
    ...
}
```

- **编程式 `RebacTemplate`**：提供 `check(...)`、`require(...)`、`batchCheck(...)`、`grant(...)`、`revoke(...)`、`writeTuples(...)`、`listObjectIds(...)`、`expand(...)`。
- **主体解析 SPI `RebacSubjectResolver`**：默认从网关注入头 / Sa-Token 解析 `user:{userId}`（并显式校验 `tenantId` 存在）；`mate-agent` 等服务可提供自定义 Bean 支持解析 `agent:{agentId}`。
- **非 HTTP / 后台异步上下文传播（P2-1）**：
  - 提供 `RebacContext.runAs(tenantId, subjectRef, runnable)` 与 `RebacContextTaskDecorator`（对齐 `TenantContextTaskDecorator`），供定时任务、MQ 消费与 Agent 异步子任务显式传递发起人或受限 `agent:{code}` 主体；
  - **严禁**效仿旧 `AgentAuthContext` 在 `HttpServletRequest == null` 时默认 `isAdmin() == true`。后台线程缺失显式主体时默认 fail-closed 拒绝。

### 7.3 列表分页查询双策略：JSqlParser AST 改写（P0-3）

为保持 `mate-security-starter` 零反向依赖，由 `mate-rebac-starter` 提供独立的 `@RebacListFilter` + `RebacListFilterInterceptor`（MyBatis Plus `InnerInterceptor`，标注 **`@Order(25)`**）：

- **拦截器链精确顺序**（对齐 `DataSourceAutoConfiguration#mybatisPlusInterceptor`）：
  `TenantLineInterceptor (@Order(10))` → `DataScopeInterceptor (@Order(20))` → **`RebacListFilterInterceptor (@Order(25))`** → `BlockAttackInnerInterceptor` → `PaginationInnerInterceptor`（最后执行，保证 `COUNT(*)` 总数正确）。
- **严禁字符串尾拼 SQL**：必须使用仓库已有的 **JSqlParser AST** 解析并修改 `PlainSelect`：
  - 将原 `WHERE` 表达式用 `Parenthesis` 包裹，再通过 `AndExpression` 追加 `id IN (...)`（空集合为 `1 = 0`），彻底杜绝：
    - `ORDER BY` / `GROUP BY` / `LIMIT` 导致的尾拼语法崩溃；
    - `WHERE a = 1 OR b = 2` 因 `AND` 优先级高于 `OR` 被改写为 `a = 1 OR (b = 2 AND id IN (...))` 的**静默越权**！
  - ID 值严格校验正则 `^[A-Za-z0-9_-]+$`（或使用参数绑定），防止 SQL 注入。

```java
@RebacListFilter(
    objectType = "project",
    relation = "can_read",
    idColumn = "id",
    includeTables = {"mate_agent_project"}
)
public PageResult<ProjectVO> pageProjects(ProjectPageReq req) { ... }
```

- **策略 A（`listObjects` 返回 `truncated == false`，可见对象数 ≤ `list-objects-max-limit`）**：走上述 JSqlParser `AND id IN (...)` 下推分页。
- **策略 B（`truncated == true`，可见对象数或扫描元组预算触顶）**：跳过 `IN` 拼接，使用 `RebacPageFetcher` 按基础租户条件分批（如 `2 * pageSize`）拉取候选记录，调用 `batchCheck` 过滤并流式凑满一页。
- **与现有 `@DataPermission` 协同**：传统后台表继续使用 `@DataPermission`，协作共享资源使用 `@RebacListFilter`，两者互不干扰。

---

## 8. 分布式业务写入与关系图同步一致性

### 8.1 资源创建 / 共享 / 撤权（修正撤权先后顺序 P2-2）

1. **创建与授权（Grant）**：
   - 在业务本地事务内写业务表 + 写入 `mate_authz_outbox(status=PENDING)`；
   - 事务提交后同步调用 `IRpcAuthzService.writeTuples(...)`：
     - 成功：标记 Outbox 为 `SENT`，并将返回的 HMAC 签名 `Zookie` 回传前端或写入响应头 `X-Authz-Zookie`；
     - 瞬时失败：保留 `PENDING`，由定时任务指数退避幂等补偿重试。
2. **撤权（Revoke-First，提交前同步）**：
   - 不可在本地事务已提交后再撤权企图回滚业务事务（事务提交后已无法回滚）；
   - 正确顺序：**在本地业务事务提交前**同步调用 `IRpcAuthzService.writeTuples(deletes)` → RPC 失败则直接抛错让业务事务回滚（fail-closed）；若撤权成功但本地 DB 后续提交失败，系统停留在**已撤权的安全侧状态**，并由对账任务告警/修复。

### 8.2 组织架构 / 角色变更（异步事件驱动）

- 复用 `mate-mq-starter` 的 `EventPublisher`：
  - `mate-system` 在部门新建/调整父节点/删除、用户变更所属部门等事务提交后发布领域事件；
  - `vip.mate.system.authz.trigger.event` 消费事件，幂等增删 `dept#parent`、`dept#member` 元组（推进 `org_revision`），并主动刷新相关用户的 `mate:authz:subsets` 闭包缓存。

### 8.3 定时对账巡检（复用 `mate-job-starter`）

- XXL-Job 每日或按需扫描关键业务关系表（如 `mate_agent_project_member`）与 `mate_authz_tuple` 差异，输出告警日志并支持按租户触发修复。

---

## 9. 错误码、安全约束与可观测性

### 9.1 错误码（`AuthzErrorCode`，遵循 `{MODULE}{TYPE}{SEQ}`）

| 错误码 | 含义 | HTTP 语义 |
|--------|------|----------|
| `SECA101` | 无效的 `ObjectRef` / `SubjectRef` / `tenantId` 格式 | 400 |
| `SECA102` | DSL 语法错误或静态语义校验失败 | 400 |
| `SECA103` | 无效、签名校验失败、跨租户或超界的 `Zookie` 令牌 | 400 |
| `SECA104` | 模型变更兼容性预检失败（删除的 `type/relation` 仍有存量元组） | 409 |
| `SECB101` | ReBAC 权限校验未通过 | 403 |
| `SECB102` | 未找到当前租户激活的授权模型 | 403 / 500 |
| `SECB103` | 权限图求值超出最大深度或节点访问上限 | 403 / 500 |
| `SECC101` | 授权服务 RPC 调用不可用（fail-closed） | 503 |

### 9.2 安全与 Fail-Closed 清单

- `IRpcAuthzService` **严禁**标注 `@CrossTenantRpc`。
- **入口显式租户校验（P1-1）**：`TenantDubboProviderFilter` 仅在 `DATASOURCE` 模式下对缺失 `tenantId` 抛错，`COLUMN` 模式或 `enabled=false` 时会直接放行；因此 `RpcAuthzServiceImpl` 与 `AuthzApplicationService` 入口**必须显式校验 `tenantId` 非空且通过 `TenantId.isValid`**，否则抛 `SECA101`。
- 所有 DAO SQL 强制显式绑定 `tenant_id` 条件（P0-4）。
- RPC 异常/超时默认 `FAIL_CLOSED` 抛出 `SECC101`，禁止静默放行。
- 后台/异步任务缺失显式主体时默认拒绝（P2-1）。
- 不硬编码 `if ("1".equals(userId)) return true` 绕过图引擎；在 DSL 中显式建模 `tenant:T#admin`。
- DSL `condition` 禁止任意脚本引擎，仅允许预置纯函数白名单；服务端统一注入 `now`。
- 所有元组增删均落入 `mate_authz_changelog`（记录 `operator_id`、`trace_id`、`revision`）。

### 9.3 可观测性（复用 `mate-monitor-starter`）

- `mate.authz.check.duration`（Timer，tag: `result`, `consistency`, `cache_tier`）
- `mate.authz.check.cache.hit`（Counter，tag: `tier=L1|L2|DB`）
- `mate.authz.eval.depth`（DistributionSummary，监控图递归深度）
- `mate.authz.eval.nodes`（DistributionSummary，监控单次展开节点数）
- `mate.authz.list.tuples_scanned`（DistributionSummary，监控 `ListObjects` 扫描量与截断率）
- `mate.authz.zookie.reject`（Counter，tag: `reason=bad_sig|tenant_mismatch|ahead_of_db`）
- `mate.authz.write.revision.lag`（Gauge，监控节点 `localOrgRev/localGlobalRev` 与 Redis 差距）

---

## 10. 分阶段实施计划与验收标准

| 阶段 | 范围 | 核心交付物 | 验收标准 |
|------|------|-----------|---------|
| **Phase 1：自研核心 + Starter 底座** | `mate-base`、`mate-api`、`mate-system(authz)`、`mate-rebac-starter`、`mate-monolith` | 值对象、`IRpcAuthzService`（扁平 POJO DTO）、Flyway `V1.0.4`（含 `mate_authz_tenant_seq`）、DSL 解析/编译/兼容预检器、纯领域 `Check/BatchCheck/Expand/ListObjects` 引擎、HMAC 签名 Zookie、双水位 L1/L2 + Redisson Topic + Singleflight、`@RebacCheck` + `RebacTemplate` + `RebacContext` + JSqlParser `@RebacListFilter`、双模适配器 | 单测覆盖：① `direct/computed/TTU/union/intersection/exclusion/not_expired` 与环检测/深度/扫描预算；② `mate_authz_tenant_seq` 行锁防 MVCC 提交乱序与回填防旧写新；③ 伪造/超前 Zookie HMAC 验签拒绝防穿透；④ `orgRev+objRev` 双水位缓存隔离；⑤ JSqlParser 对 `WHERE a OR b ORDER BY c LIMIT 10` 改写无语法错误且加括号；⑥ Fastjson2 RPC DTO 序列化往返；⑦ `not_expired` 缓存 TTL 裁剪；⑧ `mate-monolith` `mate.rpc.mode=local` 端到端测试 |
| **Phase 2：`mate-agent` 首个生产试点** | `mate-agent` | **前置项**：统一/规范化 `mate-agent` 默认租户 ID（`"0"` 种子租户与 `mate-system` `"1"` 默认租户映射对齐）；落地 `workspace / project / task / connector / skill` DSL；补齐 `AgentProjectCommandService` 成员角色校验（`USER` + `AGENT`）与撤权前置；替换 `ConnectorCommandService` 全租户内存过滤 | Project `OWNER/MAINTAINER/VIEWER` 越权返回 403；Connector 列表过滤下推 SQL 且支持跨组共享；异步 Agent 任务显式传递受限 `SubjectRef` |
| **Phase 3：组织同步 + 管理台可观测性** | `mate-system`、`mate-ui` | `mate_dept` 变更事件同步到 `dept#parent` / `dept#member` + Leopard 闭包缓存；管理台 DSL 编辑/兼容预检/回滚、Check 模拟测试器、Expand 权限溯源树、Changelog 审计页 | 调整部门后快速反映到资源权限；运维可直观定位某用户有/无权限的完整推导路径 |
| **Phase 4：高阶演进（按需）** | `mate-biz/mate-authz`、`mate-rebac-starter` | 独立拆出 `mate-authz` 微服务；可选增加 `OpenFga/SpiceDB` `AuthzEnginePort` 适配器 | 调用方代码零改动完成独立部署或引擎切换 |

---

## 11. 已拍板设计决策（v2 固化）

以下 4 项架构决策已按推荐方案固化，作为 Phase 1 编码基线：

1. **引擎宿主形态**：先作为 `mate-biz/mate-system` 下的独立子域 `vip.mate.system.authz`（复用库、Flyway 与端口，零新增进程，后续可整包拆出）。
2. **DSL 书写形式**：类 OpenFGA 简洁文本 DSL（可读性极强，零依赖递归下降解析器）。
3. **超级管理员策略**：在 DSL 模型中显式通过 `tenant#admin` 表达，不硬编码 `userId == "1"` 绕过图引擎，全链路统一可审计。
4. **Phase 2 首批试点**：优先试点 `mate-agent`（`Project` + `Connector`），前置对齐默认租户 ID 口径。

---

## 12. 对抗性评审修订追踪表（v1 → v2）

| 编号 | 级别 | 问题摘要 | v2 修订落点 |
|------|------|---------|-----------|
| P0-1 | P0 | `AUTO_INCREMENT` 分配序 ≠ MVCC 提交序导致撤权后永久脏缓存 + 读回填竞态 | §4 (`mate_authz_tenant_seq`)、§4.3、§6.2 |
| P0-2 | P0 | 未签名 `X-Authz-Zookie` 可伪造超大 `rev` 引发缓存全穿透 DoS | §4.3、§6.1、§6.3、§9.1 |
| P0-3 | P0 | `@RebacListFilter` 字符串尾拼 SQL 导致语法崩溃及 `OR` 优先级静默越权 | §7.3 (JSqlParser + `@Order(25)`) |
| P0-4 | P0 | `mate.tenant.enabled` 默认关闭 & `mate-system`/`mate-agent` 默认租户 ID 不一致 | §1.1、§4、§9.2、§10 |
| P1-1 | P1 | `TenantDubboProviderFilter` 仅在 `DATASOURCE` 模式拦截缺失 `tenantId` | §9.2 |
| P1-2 | P1 | 单租户全局 `rev` 写放大导致大租户缓存命中率崩盘 | §4 (`org_revision`)、§6.2 (双水位) |
| P1-3 | P1 | 虚拟线程并发扇出丢失 `ThreadLocal` 上下文及连接池死锁风险 | §5.5、§7.1 |
| P1-4 | P1 | `with not_expired` 时间条件固定 TTL 过期后仍放行 + 缺少运行时 context | §5.2、§5.5 (`validUntil`)、§6.2 |
| P1-5 | P1 | Dubbo `fastjson2` 与 `record` / `sealed interface` 多态序列化冲突 | §3.2 |
| P1-6 | P1 | `ListObjects` 缺少扫描元组数硬预算 | §5.5 (`maxTuplesScanned`)、§7.1 |
| P2-1 | P2 | 非 HTTP/后台异步场景默认 `isAdmin()==true` 过度授权 | §1.2、§7.2 (`RebacContext`)、§9.2 |
| P2-2 | P2 | 撤权“事务提交后调 RPC 再回滚”不可行 | §8.1 (Revoke-First) |
| P2-3 | P2 | `mate-monolith` 扫描 `vip.mate` 时双模 Bean 条件隔离 | §3.2 |
| P2-4 | P2 | 模型删除存量 `type/relation` 兼容预检 & Outbox DDL 的 H2 兼容性 | §4.1、§5.4.2、§9.1 (`SECA104`) |
