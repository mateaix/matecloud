---
title: Starter 总览（27 个即插即用模块）
description: MateCloud 27 个 Starter 全景表（18 个标准 Starter + 9 个高级扩展 Starter）：全部对齐仓库源码，覆盖真实 AutoConfiguration、核心注解、文件数与实现状态。
keywords: MateCloud Starter,Spring Boot 4.2 Starter,mate-cache-starter,mate-security-starter,mate-tenant-starter,mate-sso-starter,mate-ai-starter
tags:
  - Spring Boot 4.2
  - 源码核查
  - 工程实践
---

# Starter 总览

> **源码核查基准**：当前仓库包含 **27 个 Starter 模块**（`mate-starters/` 下 **18 个标准 Starter** + `mate-starters-contrib/` 下 **9 个高级扩展 Starter**）。完整文件数、核心入口类与实现边界见 **[全仓源码实现核查矩阵](/guide/source-audit-matrix)**，选型权衡见 **[技术栈深度选型与权衡](/architecture/tech-stack-decisions)**。

## 设计理念

每个 Starter 遵循 Spring Boot 4.x 自动配置规范（`META-INF/spring/org.springframework.boot.AutoConfiguration.imports`）：

- 引入 Maven 依赖即自动生效，业务模块零样板 `@Bean`；
- 通过 `mate.*`（或底层框架原生前缀）控制开关；
- 关键组件均标注 `@ConditionalOnMissingBean` / `@ConditionalOnProperty`，支持平滑覆盖。

## 核心基座 Starter（7 个，`mate-starters/`）

| Starter | Java 文件 | 核心能力与源码入口 |
| --- | --- | --- |
| [mate-ds-starter](/starters/ds) | 3 | MyBatis-Plus 3.5.19 + Druid 1.2.28 + Flyway（`DataSourceAutoConfiguration`，自动收集 `InnerInterceptor` 链） |
| [mate-web-starter](/starters/web) | 8 | 全局异常处理 + Jackson + DevTools（`WebAutoConfiguration` / `DevtoolsAutoConfiguration`） |
| [mate-cache-starter](/starters/cache) | 20 | Caffeine L1 + Redis L2（手动装配 `RedissonClient` 兼容 Boot 4.x）+ `@DistributedLock` + 雪花 ID + `MateRedisKey` |
| mate-nacos-starter | 1 | Nacos 3.3.1 注册发现与配置中心最小装配（`NacosAutoConfiguration`） |
| mate-rpc-starter | 6 | Dubbo 3.3.8 RPC 装配与链路透传（`RpcAutoConfiguration` / `RpcTraceAutoConfiguration`） |
| [mate-sa-token-starter](/starters/sa-token) | 4 | Sa-Token 1.46.0 Servlet / Reactor 双栈（`SaTokenAutoConfiguration` + `RedisStpInterface`） |
| mate-monitor-starter | 3 | Actuator + Prometheus + Trace 透传（`MonitorAutoConfiguration` / `TraceAutoConfiguration`） |

## 业务能力 Starter（11 个，`mate-starters/`）

| Starter | Java 文件 | 核心能力与源码入口 |
| --- | --- | --- |
| [mate-mq-starter](/starters/mq) | 12 | RabbitMQ + 延迟队列 + 领域事件桥接（`RabbitMqAutoConfiguration` / `DelayQueueAutoConfiguration` / `DomainEventAutoConfiguration`） |
| mate-job-starter | 6 | XXL-Job 执行器自动注册（`XxlJobAutoConfiguration`） |
| [mate-security-starter](/starters/security) | 34 | `@ApiSign`、`@RateLimit`、`@AuditLog`、`@DataPermission`、`@Idempotent`、`@RepeatSubmit`、`@Desensitize` 与字段加密 `EncryptTypeHandler` |
| [mate-file-starter](/starters/file) | 17 | 统一文件 SPI（`FileTemplate` / `@FileProvider`），内置 `MinioFileStorage` 与通用 `S3StorageClient` |
| mate-file-oss | 3 | 阿里云 OSS 扩展实现（`OssAutoConfiguration` / `OssFileStorage`） |
| mate-excel-starter | 6 | `@ExcelExport` / `@ExcelImport`（EasyExcel 4.0.3，`ExcelAutoConfiguration`） |
| [mate-tenant-starter](/starters/tenant) | 21 | 多租户行级 / Schema / 独立数据源隔离 + `@Async` 与 Dubbo 租户透传（`TenantAutoConfiguration`） |
| mate-sms-starter | 15 | 短信 SPI（`@SmsProvider` / `DefaultSmsProviderResolver` / `SmsAutoConfiguration`） |
| mate-channel-starter | 3 | 渠道配置存储与加解密（`ChannelConfigAutoConfiguration` / `DbChannelConfigStore` / `ChannelCrypto`） |
| mate-sso-starter | 41 | 企微 / 钉钉 / 飞书 / LDAP 统一身份源 SPI（`@IdentityProvider`、`WechatWorkProvider`、`DingTalkProvider`、`FeishuProvider`、`LdapProvider`） |
| mate-menu-starter | 3 | 服务启动时按 `menu-manifest.yml` 自动注册后台菜单（`MenuAutoRegistrar` / `MenuStarterAutoConfiguration`） |

## 高级扩展 Starter（9 个，`mate-starters-contrib/`）

| Starter | Java 文件 | 真实定位与源码入口 |
| --- | --- | --- |
| [mate-ai-starter](/starters/ai) | 8 | Spring AI 2.1.1 + 静态 `@Bean AiToolRegistry` 自动发现 `@Tool` + 网关 HMAC 鉴权 `AiAuthInterceptor` |
| mate-model-starter | 3 | 模型配置存储与工厂（`ModelStarterAutoConfiguration` / `DbModelConfigStore` / `ModelFactory`） |
| mate-gray-starter | 4 | Dubbo 灰度上下文与 Consumer/Provider 过滤器（`GrayAutoConfiguration`） |
| mate-sentinel-starter | 3 | Sentinel Web/Dubbo 装配与全局降级异常处理器（`SentinelAutoConfiguration` / `SentinelDubboConfiguration`） |
| mate-sharding-starter | 3 | ShardingSphere 分库分表算法（`MateDbShardingAlgorithm` / `MateTableShardingAlgorithm`） |
| mate-flow-starter | 5 | 轻量内存流程引擎（`FlowEngine` / `FlowInstance` / `FlowNode`） |
| mate-rule-starter | 2 | 轻量规则引擎封装（`RuleEngine` / `RuleAutoConfiguration`） |
| mate-seata-starter | 1 | Seata 最小开关式自动装配（`SeataAutoConfiguration`，依赖原生 Seata Starter） |
| mate-test-starter | 5 | Testcontainers（MySQL / Redis / RabbitMQ）+ `@MateTest` / `@MateIntegrationTest` |

## 引入方式

```xml
<dependency>
    <groupId>vip.mate</groupId>
    <artifactId>mate-cache-starter</artifactId>
</dependency>
```

版本号由根 `pom.xml` / `mate-bom` 统一管理，业务模块无需显式声明 `<version>`。
