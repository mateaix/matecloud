---
title: mate-sa-token-starter
description: Sa-Token 1.46.0（Spring Boot 4 适配）双栈认证鉴权 Starter：通过 @ComponentScan 隔离 Servlet 与 WebFlux，内置 RedisStpInterface 与超管通配权限。
tags:
  - 安全治理
  - Spring Boot 4.2
---

# mate-sa-token-starter

基于 **Sa-Token 1.46.0**（Spring Boot 4 适配版）的认证鉴权 Starter（4 个 Java 文件），同时支持 **Servlet（业务服务）** 与 **Reactor / WebFlux（`mate-gateway`）** 双栈运行。

## 源码级关键机制

1. **避免 WebFlux 启动加载 `WebMvcConfigurer`**：`SaTokenAutoConfiguration` 采用 `@ComponentScan` 而非 `@Import` 扫描同包配置，确保网关在无 Servlet 环境时不会强制加载 MVC 类。
2. **开箱即用 `RedisStpInterface`**：只要容器内存在 `StringRedisTemplate` 且业务侧未自定义 `StpInterface`，自动装配基于 Redis 的权限/角色解析器（支持网关侧覆盖为响应式版本）。
3. **超管通配权限**：`ROLE_ADMIN` 角色自动授予通配权限 `"*"`，防止新增业务菜单权限码后因 Redis 旧会话缓存未刷新导致超管被误拦 `403`。

## 权限校验用法

```java
// 注解方式
@SaCheckPermission("user:list")
@GetMapping("/api/v1/users")
public Result<List<UserResponse>> list() { ... }

@SaCheckRole("admin")
@DeleteMapping("/api/v1/users/{id}")
public Result<Void> delete(@PathVariable Long id) { ... }
```

## 网关与下游协同

- `mate-gateway`（`:9010`）在 WebFlux 层统一校验 Token 有效性并放行登录/注册/验证码白名单；
- 校验通过后透传用户/租户/权限上下文至下游微服务，实现网关 + 服务端双重校验。
