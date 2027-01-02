package vip.mate.agent.infrastructure.authz;

/**
 * Standard ReBAC namespace DSL and type/relation constants for {@code mate-agent} (RFC-065 §5.2).
 */
public final class AgentRebacModelConstants {

    private AgentRebacModelConstants() {
    }

    public static final String TYPE_USER = "user";
    public static final String TYPE_AGENT = "agent";
    public static final String TYPE_TENANT = "tenant";
    public static final String TYPE_DEPT = "dept";
    public static final String TYPE_GROUP = "group";
    public static final String TYPE_WORKSPACE = "workspace";
    public static final String TYPE_PROJECT = "project";
    public static final String TYPE_CONNECTOR = "connector";
    public static final String TYPE_TASK = "task";
    public static final String TYPE_SKILL_PACKAGE = "skill_package";

    // Project relations
    public static final String REL_WORKSPACE = "workspace";
    public static final String REL_OWNER = "owner";
    public static final String REL_MAINTAINER = "maintainer";
    public static final String REL_VIEWER = "viewer";
    public static final String REL_BLOCKED = "blocked";
    public static final String REL_CAN_READ = "can_read";
    public static final String REL_CAN_WRITE = "can_write";
    public static final String REL_CAN_MANAGE = "can_manage";

    // Connector relations
    public static final String REL_SHARED_WITH = "shared_with";
    public static final String REL_CAN_USE = "can_use";
    public static final String REL_CAN_EDIT = "can_edit";

    // Common userset relations
    public static final String REL_MEMBER = "member";
    public static final String REL_ADMIN = "admin";

    public static final String DEFAULT_MODEL_DSL = """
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

            type task
              relations
                define project: [project]
                define owner: [user, agent] or owner from project
                define viewer: [user, agent] or owner or viewer from project
                define can_read: viewer
                define can_write: owner

            type skill_package
              relations
                define tenant: [tenant]
                define owner: [user]
                define shared_with: [user, dept#member, group#member, tenant#member, user:*]
                define can_use: owner or shared_with or admin from tenant
                define can_edit: owner or admin from tenant
            """;
}
