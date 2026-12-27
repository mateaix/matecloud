---
title: 项目结构
description: MateCloud 42 个 Maven 模块（含 root 与 -Pmonolith）完整目录树，包含 18 个标准 Starter、9 个高级扩展 Starter、独立 mate-agent 智能体服务、mate-cli 与 Vue 3 / VitePress 前端。
tags:
  - 微服务架构
  - 源码核查
  - 工程实践
---

# 项目结构

> 当前仓库（`v5.0.8`）共包含 **42 个 Maven 模块**（根 POM + 40 个常驻子模块 + `-Pmonolith` Profile 下的 `mate-monolith`）。逐模块实现深度见 **[全仓源码实现核查矩阵](/guide/source-audit-matrix)**。

```text
matecloud/
├── mate-bom/                     # 统一依赖物料清单（BOM）
├── mate-common/                  # 纯类型库（零自动配置）
│   ├── mate-base/                # BaseEntity, Result, BizException, ErrorCode, SnowflakeUtil, mate-defaults.yml
│   └── mate-api/                 # RPC 接口、命令、响应、枚举
│
├── mate-starters/                # 18 个即插即用 Starter（7 核心基座 + 11 业务能力）
│   ├── mate-ds-starter/          # MyBatis-Plus 3.5.19 + Druid 1.2.28 + Flyway
│   ├── mate-web-starter/         # 全局异常处理 + Jackson + DevTools
│   ├── mate-cache-starter/       # Caffeine L1 + Redisson 4.9 L2 + @DistributedLock + 雪花 ID + MateRedisKey
│   ├── mate-nacos-starter/       # Nacos 3.3.1 注册发现 + 配置中心
│   ├── mate-rpc-starter/         # Dubbo 3.3.8 + Trace 透传
│   ├── mate-sa-token-starter/    # Sa-Token 1.46.0（Servlet + Reactor 双栈）
│   ├── mate-monitor-starter/     # Actuator + Prometheus + Micrometer Tracing
│   ├── mate-mq-starter/          # RabbitMQ + 延迟队列 + 领域事件桥接
│   ├── mate-job-starter/         # XXL-Job 执行器
│   ├── mate-security-starter/    # @ApiSign @RateLimit @AuditLog @DataPermission @Idempotent @RepeatSubmit @Desensitize
│   ├── mate-file-starter/        # 统一文件 SPI（MinIO + S3StorageClient）
│   ├── mate-file-oss/            # 阿里云 OSS 扩展实现
│   ├── mate-excel-starter/       # @ExcelExport / @ExcelImport（EasyExcel 4.0.3）
│   ├── mate-tenant-starter/      # 多租户（行级 / Schema / 独立数据源）
│   ├── mate-sms-starter/         # 短信 SPI（@SmsProvider）
│   ├── mate-channel-starter/     # 渠道配置加密存储
│   ├── mate-sso-starter/         # 企微 / 钉钉 / 飞书 / LDAP 统一身份源（41 Java 文件）
│   └── mate-menu-starter/        # menu-manifest.yml 自动菜单注册
│
├── mate-starters-contrib/        # 9 个高级扩展 Starter（按需引入）
│   ├── mate-ai-starter/          # Spring AI 2.1.1 + @Tool + MCP + 网关签名校验
│   ├── mate-model-starter/       # 模型配置存储与工厂
│   ├── mate-gray-starter/        # 灰度发布（Dubbo Filter + Context）
│   ├── mate-sentinel-starter/    # Sentinel Web/Dubbo 限流降级
│   ├── mate-sharding-starter/    # ShardingSphere 分库分表算法
│   ├── mate-flow-starter/        # 轻量工作流引擎
│   ├── mate-rule-starter/        # 轻量规则引擎
│   ├── mate-seata-starter/       # Seata 最小自动装配
│   └── mate-test-starter/        # Testcontainers + @MateTest / @MateIntegrationTest
│
├── mate-gateway/                 # API 网关（WebFlux, :9010, 5 条核心路由含 ws://）
├── mate-auth/                    # 认证服务（:9020）
├── mate-agent/                   # 独立智能体平台（:9070, 29 控制器 / 28 Flyway 迁移 / 40 测试文件）
├── mate-biz/
│   ├── mate-system/              # 系统管理（:9030, DDD 示范 + 4 份 Flyway 迁移）
│   └── mate-notice/              # 通知服务（:9050）
├── mate-monolith/                # 单体聚合入口（-Pmonolith 激活）
├── mate-cli/                     # CLI 工具 + 只读 MCP Server（Picocli, 13 子命令 + --mcp）
└── mate-ui/                      # pnpm monorepo 前端（Vue 3.5.48 + Vite 8.4.6 + Element Plus 2.13.7 + TS 6）
    ├── apps/admin/               # 管理后台 SPA（dev :3000 / 容器 :8888）
    ├── apps/docs/                # VitePress 2 文档站（dev :5175）
    └── packages/                 # 共享包（core, hooks, ui, utils — 含 18 个 Ai* 组件）
```

## 核心目录职责

- **`mate-common`**：只存放纯类型（DTO、Dubbo RPC 接口、枚举、异常、基础默认配置 `mate-defaults.yml`），**不包含自动配置**。
- **`mate-starters` / `mate-starters-contrib`**：横切能力封装，引入即生效。详见 [Starter 总览](/starters/overview)。
- **`mate-agent`**：独立智能体微服务（已彻底替代早期耦合的 `mate-ai`），`domain/` 保持零 Spring/MyBatis/Jakarta 依赖（由静态 grep 门禁验证），详见 [智能体平台总览](/agent/overview)。
- **`mate-biz`**：业务微服务目录，遵循 [DDD 四层架构](/architecture/ddd)。
- **`mate-cli`**：Picocli 命令行工具与只读 stdio MCP Server，详见 [CLI 工具](/cli/overview)。
- **`mate-ui`**：Vue 3 管理端与 VitePress SEO/GEO 文档站，详见 [前端开发](/frontend/overview)。
