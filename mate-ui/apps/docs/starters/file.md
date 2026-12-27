---
title: mate-file-starter & mate-file-oss
description: MateCloud 统一文件存储 SPI（FileTemplate / @FileProvider），支持 MinIO、通用 S3StorageClient 与扩展模块 mate-file-oss（阿里云 OSS）。
---

# mate-file-starter

统一对象存储 Starter（17 个 Java 文件），通过 **`@FileProvider` + `FileStorage` SPI** 解耦具体云厂商；配套扩展模块 **`mate-file-oss`**（3 个 Java 文件）提供阿里云 OSS 实现。

## 真实核心类

| 类 / 注解 | 职责 |
| --- | --- |
| `FileStorage` / `AbstractFileStorage` | 对象存储统一 SPI 接口与模板基类 |
| `@FileProvider` | 标注存储实现厂商标识，自动注册到 `FileStorageRegistry` |
| `FileTemplate` / `FileStorageResolver` | 业务侧统一门面与多存储动态解析 |
| `MinioFileStorage` | MinIO / S3 兼容默认实现（底层基于 AWS S3 SDK 2.46.17，POM 托管 MinIO 8.6.0） |
| `S3StorageClient` | AWS S3 SDK 2.46.17 通用 S3 兼容客户端 |
| `OssFileStorage`（`mate-file-oss`） | 阿里云 OSS 扩展实现（`OssAutoConfiguration`） |

## 提供的能力

- 单文件 / 分片上传（`UploadCommand` / `MultipartUpload`）
- 流式下载与对象元信息查询（`FileObject`）
- 预签名临时访问 URL 生成
- 多存储提供商动态切换（MinIO / S3 兼容 / 阿里云 OSS）

## 配置示例

```yaml
mate:
  file:
    minio:
      endpoint: http://127.0.0.1:9000
      access-key: ${MINIO_ACCESS_KEY:minioadmin}
      secret-key: ${MINIO_SECRET_KEY:minioadmin}
      bucket: mate-files
```
