-- =============================================================================
-- V1.0.4 — 自研 ReBAC (Google Zanzibar 风格) 授权引擎表结构 (RFC-065 v2)
--
-- 说明:
--   1. mate_authz_* 表显式不加入 MateTenantLineHandler 白名单，所有 SQL 均显式绑定 tenant_id。
--   2. mate_authz_tenant_seq 采用行锁 FOR UPDATE 分配租户内严格单调递增的 revision，
--      根治 AUTO_INCREMENT 分配序 ≠ MVCC 提交序导致撤权后永久脏缓存的问题。
--   3. mate_authz_tuple.subject_relation 禁止 NULL（无关系存空串 ''），确保联合唯一索引 uk_tuple 生效。
-- =============================================================================

CREATE TABLE `mate_authz_tenant_seq` (
  `tenant_id` varchar(32) NOT NULL COMMENT '租户ID',
  `global_revision` bigint unsigned NOT NULL DEFAULT 0 COMMENT '租户内全局单调递增修订号',
  `org_revision` bigint unsigned NOT NULL DEFAULT 0 COMMENT '租户内组织/容器/模型级修订号',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='ReBAC 租户单调版本序列(行锁防 MVCC 提交乱序)';

CREATE TABLE `mate_authz_model` (
  `id` varchar(64) NOT NULL,
  `tenant_id` varchar(32) NOT NULL DEFAULT '1' COMMENT '租户ID',
  `model_version` varchar(32) NOT NULL COMMENT '模型版本号(如 v1, v2)',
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
