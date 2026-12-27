---
title: 全仓源码实现核查矩阵（Source-to-Doc Audit）
description: MateCloud 42 个 Maven 模块、27 个 Starter、mate-agent（29 控制器 / 28 Flyway 迁移 / 40 测试文件 / 22 模型预设）、mate-cli（13 子命令 + 8 只读 MCP 工具）逐项对照源码的真实实现深度核查报告。
keywords: MateCloud 源码核查,Spring Boot 4.2 实战,Starter 实现清单,DDD 架构门禁,mate-agent 源码,mate-cli MCP,技术债透明化
tags:
  - 源码核查
  - Spring Boot 4.2
  - 微服务架构
  - 工程实践
image: /screenshots/matecloud-architecture.png
faq:
  - q: 这份文档核查矩阵的数据来源是什么？
    a: 全部数字、类名、注解与迁移版本均直接采集自仓库 dev 分支源码（pom.xml、src/main/java、src/test/java 与 db/migration/*.sql），可通过文末可复现命令在本地独立核验。
  - q: MateCloud 究竟有多少个 Maven 模块和 Starter？
    a: 精确数量为 42 个 Maven 模块（根 POM + 40 个常驻子模块 + -Pmonolith Profile 激活的 mate-monolith），其中包含 27 个 Starter（mate-starters/ 下 18 个标准 Starter + mate-starters-contrib/ 下 9 个高级扩展 Starter）。
  - q: 哪些能力已经完整实现，哪些只是最小自动装配或规划中？
    a: 核心业务服务（mate-gateway/auth/system/notice/agent）、mate-security-starter（34 文件）、mate-sso-starter（41 文件）、mate-tenant-starter（21 文件）、mate-cache-starter（20 文件）、mate-file-starter（17 文件）与 mate-cli（13 命令 + 8 只读 MCP）均为完整实现；mate-seata-starter（1 文件）、mate-rule-starter（2 文件）等为轻量装配封装；Rust/Tauri 2 桌面打包处于架构规划阶段，现有桌面端由同生态开源 MateOne / MateDive 承担。
  - q: 如何独立验证 mate-agent 的 Domain 层真的没有框架依赖？
    a: 在仓库根目录执行 rg "org\.springframework|com\.baomidou|jakarta\." mate-agent/src/main/java/vip/mate/agent/domain，零输出即表示领域层 100% 纯净。
---

# 全仓源码实现核查矩阵

> **工程诚实度宣言**：技术文档最廉价的是形容词，最稀缺的是 **可验证的源码真值**。本文档逐项对照 MateCloud（`v5.1.8` / `dev` 分支）真实源码，区分 **「完整实现」**、**「轻量自动装配 / 契约封装」** 与 **「架构规划中」**，附带精确文件数、入口类与本地自检命令。

## 状态图例

- **✅ 已完整实现**：具备完整业务/基础设施代码、配置绑定与异常处理，可直接用于开发与生产联调。
- **⚙️ 轻量装配就绪**：提供自动配置、SPI 或薄封装（依赖底层官方 Starter 或外部服务配合）。
- **🗺️ 规划中 / 生态协同**：仓库内暂无原生实现，明确给出路线图或同生态开源替代。

## 一、核心依赖真值表（直接对齐根 `pom.xml`）

| 依赖 / 栈 | 精确版本 | 源码位置与关键备注 |
| --- | --- | --- |
| **Java** | `21` | `compiler.source/target=21`，支持虚拟线程与模式匹配 |
| **Spring Boot** | `4.2.1` | 顶层 parent，基准为 Spring Framework 7.x |
| **Spring Cloud** | `2026.0.1` | `spring-cloud-dependencies` BOM |
| **Spring Cloud Alibaba** | `2025.1.0.0` | `spring-cloud-alibaba-dependencies` BOM |
| **Nacos Client** | `3.3.1` | 根 POM 显式覆盖 Alibaba BOM 默认的 `3.1.1` |
| **Apache Dubbo** | `3.3.8` | `dubbo-bom` |
| **MyBatis-Plus** | `3.5.19` | 配套 `dynamic-datasource 4.6.0` |
| **Druid / MySQL** | `1.2.28` / `8.3.0` | 连接池与驱动 |
| **Sa-Token** | `1.46.0` | Spring Boot 4 适配版（Servlet + Reactor） |
| **Redisson** | `4.9.0` | 在 `CacheAutoConfiguration` 中手动构建以兼容 Boot 4.x |
| **Spring AI** | `2.1.1` | 适配 Spring Boot 4.x 的 `spring-ai-bom` |
| **MapStruct / Lombok** | `1.6.3` / `1.18.36` | 含 `lombok-mapstruct-binding 0.2.0` |
| **EasyExcel / Smart-Doc** | `4.0.3` / `3.0.9` | 零 Swagger 注解静态 API 文档生成 |
| **MinIO / AWS S3 SDK** | `8.6.0` / `2.46.17` | 统一对象存储双客户端（`MinioFileStorage` 底层走 AWS S3 SDK） |
| **安全与基础库基线** | `BouncyCastle 1.87` / `Guava 33.8.0-jre` / `Commons Lang3 3.22.0` | Dependabot 告警全量修复（164/165 已闭环，仅剩 `apps/mobile` 上游 `uni-app` 锁定项） |
| **前端（`apps/admin`）** | `Vue 3.5.48` / `Vite 8.4.6` | `Element Plus 2.13.7` · `TypeScript 6.0.2` · `Pinia 3.0.4` · `ECharts 6.1.0` · `vue-i18n 11.7.0` · `Axios 1.23.0` |

## 二、核心服务、网关、单体与 CLI 核查

| 模块 | 端口 / 形态 | 源码关键指标 | 核心实现亮点 | 状态 |
| --- | --- | --- | --- | --- |
| `mate-gateway` | `:9010`（WebFlux） | 5 条核心路由 | `/api/v1/{auth,users,departments,admin,sso,notices,agent}/**` 与 `lb:ws://mate-agent`（`/ws/agent/bridge`） | ✅ |
| `mate-auth` | `:9020` | 独立认证服务 | 账号密码/短信/滑块验证、Token 签发与权限缓存构建 | ✅ |
| `mate-system` | `:9030` | 4 份 Flyway 迁移 · 11 测试文件 | DDD 四层示范、RBAC、租户/字典/参数、`V1.0.3` 已软删旧 `/ai/*` 菜单 | ✅ |
| `mate-notice` | `:9050` | 独立通知服务 | 短信/邮件/站内信适配器 | ✅ |
| `mate-agent` | `:9070` | **29 控制器 · 9 出站适配器 · 28 迁移 · 40 测试** | 独立智能体中枢，22 预设加密模型池（18 对话 + 4 向量）、健康熔断故障转移、`domain/` 零框架依赖 | ✅ |
| `mate-monolith` | `-Pmonolith` | 聚合启动入口 | 复用全部业务模块，零代码分叉切换单体开发模式 | ✅ |
| `mate-cli` | Picocli 单 JAR | **13 子命令 + 8 只读 MCP 工具** | 含 `shell` REPL（单 JVM）与 `--mcp` stdio（`stdout → stderr` 隔离） | ✅ |

> **测试覆盖分布（共 82 个 `*Test.java` 文件）**：`mate-agent` 40 个、`mate-starters*` 26 个（含 `GlobalExceptionHandlerTest`）、`mate-system` 11 个、`mate-gateway/auth/notice` 5 个。

## 三、标准 Starter 核查（`mate-starters/`，共 18 个）

| 模块 | Java 数 | 核心入口类 / 注解 | 实现边界与核查备注 | 状态 |
| --- | --- | --- | --- | --- |
| `mate-sso-starter` | 41 | `@IdentityProvider`、`WechatWorkProvider`、`DingTalkProvider`、`FeishuProvider`、`LdapProvider` | 四大企业身份源 SPI 与完整配置模型 | ✅ |
| `mate-security-starter` | 34 | `@ApiSign`、`@RateLimit`、`@AuditLog`、`@DataPermission`、`@Idempotent`、`@RepeatSubmit`、`@Desensitize`、`EncryptTypeHandler` | 含 `CachedBodyFilter` 与 `IdempotentTokenController` | ✅ |
| `mate-tenant-starter` | 21 | `TenantAutoConfiguration`、`MateTenantLineHandler`、`TenantContextTaskDecorator` | 行级拦截器 `@Order(10)` + `@Async` / Dubbo 租户透传 | ✅ |
| `mate-cache-starter` | 20 | `CompositeCacheManager`、`@DistributedLock`、`SnowflakeUtil`、`MateRedisKey` | 手动构建 `RedissonClient` 兼容 Boot 4.x，补齐命令响应超时 | ✅ |
| `mate-file-starter` | 17 | `FileTemplate`、`@FileProvider`、`MinioFileStorage`、`S3StorageClient` | 支持 MinIO 与 S3 兼容协议 + 分片上传模型 | ✅ |
| `mate-sms-starter` | 15 | `@SmsProvider`、`DefaultSmsProviderResolver`、`SmsAutoConfiguration` | 多短信供应商 SPI 抽象 | ✅ |
| `mate-mq-starter` | 12 | `RabbitMqAutoConfiguration`、`DelayQueueAutoConfiguration`、`DomainEventAutoConfiguration` | RabbitMQ + 延迟队列 + 领域事件桥接 | ✅ |
| `mate-web-starter` | 8 | `WebAutoConfiguration`、`DevtoolsAutoConfiguration` | 全局异常处理、Jackson 配置与开发辅助 | ✅ |
| `mate-rpc-starter` | 6 | `RpcAutoConfiguration`、`RpcTraceAutoConfiguration` | Dubbo 3.3 装配与链路透传 | ✅ |
| `mate-job-starter` | 6 | `XxlJobAutoConfiguration` | XXL-Job 执行器自动注册 | ✅ |
| `mate-excel-starter` | 6 | `@ExcelExport`、`@ExcelImport`、`ExcelAutoConfiguration` | EasyExcel 4.0.3 注解式导入导出 | ✅ |
| `mate-sa-token-starter` | 4 | `SaTokenAutoConfiguration`、`RedisStpInterface`、`StpUserUtil` | `@ComponentScan` 隔离 WebFlux；`ROLE_ADMIN` 通配 `"*"` | ✅ |
| `mate-ds-starter` | 3 | `DataSourceAutoConfiguration` | 自动收集 `InnerInterceptor` 链并置分页于末尾 | ✅ |
| `mate-monitor-starter` | 3 | `MonitorAutoConfiguration`、`TraceAutoConfiguration` | Actuator / Prometheus / Micrometer 透传 | ✅ |
| `mate-file-oss` | 3 | `OssAutoConfiguration`、`OssFileStorage` | 阿里云 OSS 扩展实现 | ✅ |
| `mate-channel-starter` | 3 | `ChannelConfigAutoConfiguration`、`DbChannelConfigStore`、`ChannelCrypto` | 渠道凭证数据库存储与加解密 | ✅ |
| `mate-menu-starter` | 3 | `MenuAutoRegistrar`、`MenuManifest` | 按 `menu-manifest.yml` 自动注册后台菜单 | ✅ |
| `mate-nacos-starter` | 1 | `NacosAutoConfiguration` | Nacos 3.3.1 轻量自动装配入口 | ⚙️ |

## 四、高级扩展 Starter 核查（`mate-starters-contrib/`，共 9 个）

| 模块 | Java 数 | 核心入口类 | 真实深度说明（绝不虚标） | 状态 |
| --- | --- | --- | --- | --- |
| `mate-ai-starter` | 8 | `AiAutoConfiguration`、`AiToolRegistry`、`AiChatService`、`AiAuthInterceptor` | 静态 `@Bean` 注册 `@Tool` 扫描器，默认 `InMemoryChatMemoryRepository` + 网关 HMAC 校验 | ✅ |
| `mate-flow-starter` | 5 | `FlowEngine`、`FlowInstance`、`FlowNode`、`FlowStatus` | 轻量状态流引擎（非 BPMN 2.0 重量级套件） | ⚙️ |
| `mate-test-starter` | 5 | `@MateTest`、`@MateIntegrationTest`、3 个 ContainerInitializer | MySQL / Redis / RabbitMQ Testcontainers 复用 | ✅ |
| `mate-gray-starter` | 4 | `GrayAutoConfiguration`、`GrayContext`、Consumer/Provider Filter | Dubbo 链路灰度标签透传与路由上下文 | ⚙️ |
| `mate-sentinel-starter` | 3 | `SentinelAutoConfiguration`、`SentinelDubboConfiguration` | Web/Dubbo 装配与统一限流异常响应 | ⚙️ |
| `mate-sharding-starter` | 3 | `MateDbShardingAlgorithm`、`MateTableShardingAlgorithm` | ShardingSphere 标准分库分表算法实现 | ⚙️ |
| `mate-model-starter` | 3 | `ModelStarterAutoConfiguration`、`DbModelConfigStore`、`ModelFactory` | 跨服务通用模型配置存储与工厂 | ⚙️ |
| `mate-rule-starter` | 2 | `RuleAutoConfiguration`、`RuleEngine` | 轻量规则引擎薄封装 | ⚙️ |
| `mate-seata-starter` | 1 | `SeataAutoConfiguration` | 29 行开关式自动装配标记（能力由官方 Seata Starter 提供） | ⚙️ |

## 五、已明确标注的「规划中 / 生态协同」项

| 能力表述 | 当前仓库真实状态 | 落地/替代去向 |
| --- | --- | --- |
| **Rust / Tauri 2 桌面客户端** | 规划中（见 RFC-030 / RFC-031） | 现成可用桌面端由同生态开源 **[MateOne](https://github.com/mateaix/mateone)** 与 **[MateDive](https://github.com/mateaix/matedive)** 提供 |
| **`mate-cli --mcp` 聚合业务 `@Tool`** | CLI 专注 **8 个只读运维 MCP 工具** | 业务 `@Tool` 由各服务通过 Spring AI `spring-ai-starter-mcp-server-webmvc` 在 `POST /mcp` 直连暴露 |
| **信创全栈离线气隙交付 / 本体中心** | 不在开源版内 | 由 **[太一智能体商业版（mate.vip）](https://mate.vip)** 提供 |

## 六、本轮核查已修复的历史文档偏差

1. `starters/overview.md` 与 `project-structure.md` / `README.md`：`21 个 Starter（13+8）` → 修正为真实的 **27 个 Starter（18+9）**，补全 `mate-bom`、`mate-agent`、`mate-monolith` 与 6 个缺失 Starter。
2. `cli/overview.md`：补全第 13 个真实子命令 **`shell`**（交互式 REPL）。
3. `cli/mcp.md`：纠偏为 **`McpServerMode.java` 真实的 8 个只读运维工具**，区分 Spring AI `/mcp` 业务工具直连模式。
4. `starters/file.md`：从旧示例 `FileService` 修正为真实的 **`FileTemplate` + `@FileProvider` + `S3StorageClient` + `mate-file-oss`**。
5. `deploy/database.md`：`mate-system` 迁移文件数 `3` → **`4`**（含 `V1.0.3__remove_legacy_ai_menus.sql`），并补充 `mate-agent`（`28` 份迁移，含 `V1.0.28__agent_llm_provider_enhancements.sql`）。
6. 依赖安全与工作台同步：完成 GitHub Dependabot **164 / 165** 告警升级（Maven 4 项 + `mate-ui` 直接依赖与 `pnpm-workspace.yaml` `overrides`），并同步更新 `mate-agent` 22 预设模型池/健康熔断/会话 Fork/技能与记忆工作台及 18 个 `Ai*` 前端组件清单。

## 七、可复现本地自检命令

```bash
# 1. 验证 mate-agent Domain 层零框架依赖
rg "org\.springframework|com\.baomidou|jakarta\." mate-agent/src/main/java/vip/mate/agent/domain

# 2. 查看 mate-cli 全量子命令
java -jar mate-cli/target/mate-cli.jar --help

# 3. 统计各模块源码与测试文件
find mate-agent/src/test -name '*Test.java' | wc -l

# 4. 构建单体聚合形态验证零代码分叉
mvn clean test -Pmonolith -B
```
