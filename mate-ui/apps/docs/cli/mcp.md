---
title: MCP Server（mate-cli --mcp）
description: 对齐 McpServerMode.java 源码：mate-cli --mcp 基于 JSON-RPC 2.0（2024-11-05）暴露 8 个只读运维 MCP 工具，并对比 Spring AI 直连 POST /mcp 的业务 @Tool 暴露方式。
keywords: mate-cli --mcp,MCP Server,JSON-RPC 2.0,Claude Code,MateOne,MateDive,只读运维工具
tags:
  - MCP
  - Harness Engineering
  - 安全治理
---

# MCP Server

> **源码真实性说明**：`mate-cli --mcp`（源码：`vip.mate.cli.mcp.McpServerMode`）是一个**只读运维型** [Model Context Protocol](https://modelcontextprotocol.io/) stdio 服务器（协议版本 `2024-11-05`），通过 JSON-RPC 2.0 向 Claude Code、Claude Desktop、**MateOne**、**MateDive** 等客户端暴露 **8 个平台只读诊断工具**；业务方法上的 `@Tool` 则由各服务通过 Spring AI 的 `spring-ai-starter-mcp-server-webmvc` 直接暴露在 `/mcp`。

## 启动与客户端配置

```bash
java -jar mate-cli/target/mate-cli.jar --mcp
```

在 `.claude/settings.json`（或 MateOne / MateDive 的 MCP 配置）中添加：

```json
{
  "mcpServers": {
    "matecloud": {
      "command": "java",
      "args": ["-jar", "./mate-cli/target/mate-cli.jar", "--mcp"],
      "env": {
        "NACOS_SERVER_ADDR": "127.0.0.1:8848",
        "NACOS_NAMESPACE": "dev"
      }
    }
  }
}
```

## 内置 8 个只读 MCP 工具（源码真值表）

| 工具名 | 职责说明 | 安全边界 |
| --- | --- | --- |
| `db_describe` | 查看指定数据库表结构（列、索引、行数） | 只读 |
| `db_query` | 执行只读 SQL 查询辅助排障 | 只读 |
| `service_list` | 列出 Nacos 注册的服务列表 | 只读 |
| `service_info` | 查看单个服务的实例详情（IP / 端口 / 健康 / 权重） | 只读 |
| `status` | 一屏集群总览（各实例健康状态与基础信息） | 只读 |
| `rpc_list` | 从 Nacos 查询 Dubbo RPC 接口、group 与 version | 只读 |
| `cache_get` | 类型感知地读取 Redis Key（string / hash / list / set / zset） | 只读 |
| `config_get` | 根据 `dataId` 拉取 Nacos 配置内容 | 只读 |

## 工程细节（为什么这样设计？）

1. **stdout 隔离保护**：启动时立刻执行 `System.setOut(System.err)`，确保任何第三方日志或 `System.out.println` 都不会污染 stdio 上的 JSON-RPC 2.0 帧流。
2. **默认只读安全策略**：将 CLI MCP 工具严格限定为「观察 / 诊断」，变更类操作仍走服务端 L2 人工审批门禁（`mate-agent` HITL）。
3. **支持标准握手方法**：实现 `initialize`、`notifications/initialized`、`tools/list`、`tools/call` 与 `ping`。

## 业务 `@Tool` 直连模式（Spring AI）

如需让外部 AI 直接调用业务 Service 上的 `@Tool` 方法，在对应业务服务中引入 `spring-ai-starter-mcp-server-webmvc` 并开启：

```yaml
spring:
  ai:
    mcp:
      server:
        enabled: true
        name: ${spring.application.name}
```

此时服务将在 `POST /mcp` 直接提供 MCP 传输，与 `mate-cli --mcp` 的只读集群运维工具互补。

> **深度思考**：关于为什么我们将 CLI 与 MCP 划分为「内环效率 vs 外环治理」、并刻意把 CLI MCP 限定为 8 个只读工具，参见 **[MCP vs CLI、Harness Engineering 与确定性微服务](/architecture/harness-engineering-and-mcp-vs-cli)**。
