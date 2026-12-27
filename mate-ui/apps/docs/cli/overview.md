---
title: CLI 工具（mate-cli）
description: MateCloud Picocli 命令行工具 mate-cli 全量 13 个子命令（含交互式 shell REPL）与 --mcp 只读 stdio MCP Server 使用指南。
keywords: mate-cli,Picocli,MCP Server,脚手架生成,Nacos CLI,Dubbo RPC 调试
tags:
  - 工程实践
  - MCP
  - Harness Engineering
---

# CLI 工具（mate-cli）

> **一句话定义**：`mate-cli` 是基于 **Picocli** 构建的单 JAR 全栈运维与脚手架工具（入口：`vip.mate.cli.MateCliApplication`），内含 **13 个子命令**（含交互式 `shell` REPL）以及 **`--mcp` 只读 stdio MCP Server**。

## 安装与帮助

```bash
mvn clean install -DskipTests -pl mate-cli -am
java -jar mate-cli/target/mate-cli.jar --help
```

## 完整子命令一览（13 个 + `--mcp`）

```text
Usage: mate [-hV] [--mcp] [COMMAND]

Options:
  --mcp    Run as MCP stdio server (JSON-RPC 2.0, 2024-11-05)

Commands:
  new      创建新业务模块或 DDD 聚合脚手架 (NewCommand)
  up       启动 MateCloud 集群 (UpCommand)
  down     停止 MateCloud 集群 (DownCommand)
  status   一屏集群状态总览：Nacos + /actuator/health (StatusCommand)
  logs     查看服务日志 (LogsCommand)
  service  列出与检查 Nacos 注册的服务实例 (ServiceCommand)
  config   管理 Nacos 配置中心 init/get/push/delete (ConfigCommand)
  ai       AI 工具列表、对话与提供商查看 (AiCommand)
  rpc      Dubbo RPC 接口与元信息调试 (RpcCommand)
  db       数据库表结构查看与查询 (DbCommand)
  cache    Redis 缓存键检查 (CacheCommand)
  gen      根据表结构逆向生成 DDD 代码 (GenCommand)
  shell    交互式 REPL：单 JVM 常驻、Tab 补全与命令历史 (ShellCommand)
```

## 常用操作速查

### 集群管理与观测

```bash
mate up                           # 启动集群（Docker Compose）
mate up --mvn                     # 通过 Maven 直接启动
mate down                         # 停止集群
mate status                       # Nacos + Actuator 一屏状态总览
mate logs mate-system             # 查看服务日志
mate shell                        # 进入单 JVM 交互式 REPL
```

### 服务发现与 RPC

```bash
mate service list                 # 列出 Nacos 注册的服务
mate service info mate-system     # 查看服务实例详情
mate service health               # 全实例健康检查
mate rpc list                     # 查看 Dubbo RPC 接口与 group/version
```

### Nacos 配置管理

```bash
mate config init                  # 初始化 Nacos 共享配置
mate config init --profile prod   # 使用 prod 模板
mate config get mate-infra-dev.yml
mate config push xxx.yml --file ./xxx.yml
```

## 底层实现说明

- **零 Spring Boot 上下文启动**：`mate-cli` 直接使用 Picocli + `JsonHttpClient` + `NacosClient` + JDBC / Redis 连接，毫秒级冷启动，避免每次执行 CLI 都拉起厚重 IOC 容器。
- **`shell` 交互式模式**：一次启动常驻 JVM，支持连续执行所有子命令并保留历史记录与 Tab 补全。
- **内置渲染器**：`Ansi`、`Spinner`、`Table` 零重型 TUI 依赖，在 CI 和终端中均输出清晰。

详见各子命令文档：[脚手架](/cli/scaffold) · [服务管理](/cli/service) · [配置](/cli/config) · [AI](/cli/ai) · [MCP Server](/cli/mcp)
