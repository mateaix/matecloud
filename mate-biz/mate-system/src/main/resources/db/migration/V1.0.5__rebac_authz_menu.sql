-- =============================================================================
-- V1.0.5 — ReBAC 关系授权控制台菜单与超级管理员授权
-- =============================================================================

INSERT IGNORE INTO `mate_menu` (
    `id`, `parent_id`, `name`, `name_en`, `short_name`, `path`, `component`,
    `perms`, `type`, `icon`, `sort`, `created_at`, `updated_at`, `deleted`,
    `code`, `module_code`
) VALUES (
    '134', '121', '关系授权', 'ReBAC Authz', 'ReBAC', '/system/rebac', 'system/RebacAuthz',
    'system:authz:manage', 'C', 'ShieldCheck', 7, NOW(), NOW(), 0,
    'system:rebac', 'system'
);

INSERT IGNORE INTO `mate_role_menu` (`role_id`, `menu_id`) VALUES ('1', '134');
