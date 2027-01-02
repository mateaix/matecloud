package vip.mate.system.authz.integration;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusInnerInterceptorAutoConfiguration;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import vip.mate.api.authz.dto.CheckRequest;
import vip.mate.api.authz.dto.TupleDTO;
import vip.mate.api.authz.dto.WriteTuplesRequest;
import vip.mate.starter.ds.config.DataSourceAutoConfiguration;
import vip.mate.system.admin.trigger.event.AdminDeptChangedEvent;
import vip.mate.system.admin.trigger.event.OrgDeptChangedEvent;
import vip.mate.system.authz.application.command.AuthzCommandService;
import vip.mate.system.authz.application.command.AuthzOrgSyncService;
import vip.mate.system.authz.application.query.AuthzQueryService;
import vip.mate.system.authz.infrastructure.config.AuthzDomainConfiguration;
import vip.mate.system.authz.infrastructure.dao.AuthzChangelogDao;
import vip.mate.system.authz.infrastructure.dao.AuthzTupleDao;
import vip.mate.system.authz.trigger.event.AuthzOrgSyncListener;

import javax.sql.DataSource;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end verification of org hierarchy & admin membership sync (RFC-065 Phase 3):
 * dept parent edge + admin dept edge -> multi-hop project check ALLOW -> remove member ->
 * {@code org_revision} bumps -> cached check immediately returns DENY.
 */
class AuthzOrgSyncIntegrationTest {

    private static final String MODEL = """
            schema 1.0
            type user
            type dept
              relations
                define parent: [dept]
                define member: [user] or member from parent
            type workspace
              relations
                define member: [user, dept#member]
            type project
              relations
                define workspace: [workspace]
                define viewer: [user, dept#member] or member from workspace
                define can_read: viewer
            """;

    @Configuration
    static class TestSupportConfig {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }

    @Test
    void deptAndAdminEventsPropagateThroughMultiHopHierarchyAndInvalidateCache() {
        new ApplicationContextRunner()
                .withUserConfiguration(TestSupportConfig.class, AuthzDomainConfiguration.class, AuthzOrgSyncListener.class)
                .withConfiguration(AutoConfigurations.of(
                        DataSourceAutoConfiguration.class,
                        MybatisPlusAutoConfiguration.class,
                        MybatisPlusInnerInterceptorAutoConfiguration.class))
                .withPropertyValues(
                        "spring.datasource.dynamic.enabled=false",
                        "spring.datasource.url=jdbc:h2:mem:authz_org_sync;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
                        "spring.datasource.driver-class-name=org.h2.Driver",
                        "spring.datasource.username=sa",
                        "spring.datasource.password=",
                        "spring.datasource.druid.initial-size=0",
                        "mate.rebac.enabled=true",
                        "mate.rebac.zookie-secret=org-sync-test-secret-0123456789abcdef")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    JdbcTemplate jdbc = new JdbcTemplate(context.getBean(DataSource.class));
                    createH2Schema(jdbc);

                    AuthzCommandService cmd = context.getBean(AuthzCommandService.class);
                    AuthzQueryService qry = context.getBean(AuthzQueryService.class);
                    AuthzOrgSyncListener listener = context.getBean(AuthzOrgSyncListener.class);
                    AuthzTupleDao tupleDao = context.getBean(AuthzTupleDao.class);
                    AuthzChangelogDao changelogDao = context.getBean(AuthzChangelogDao.class);

                    cmd.saveDraftModel("t1", "v1", MODEL, "org sync test", "admin");
                    cmd.activateModel("t1", "v1", false);

                    // Link project:p1 -> workspace:ws1 <- dept:child#member
                    cmd.writeTuples(WriteTuplesRequest.builder()
                            .tenantId("t1")
                            .writes(List.of(
                                    TupleDTO.builder().objectType("workspace").objectId("ws1").relation("member")
                                            .subjectType("dept").subjectId("child").subjectRelation("member").build(),
                                    TupleDTO.builder().objectType("project").objectId("p1").relation("workspace")
                                            .subjectType("workspace").subjectId("ws1").subjectRelation("").build()))
                            .operatorId("admin").build());

                    // Fire org dept event: child -> root
                    listener.onDeptChanged(new OrgDeptChangedEvent("t1", "child", null, "root", OrgDeptChangedEvent.Op.UPSERT));
                    // Fire admin dept event: u1 joins root
                    listener.onAdminDeptChanged(new AdminDeptChangedEvent("t1", "u1", null, "root", AdminDeptChangedEvent.Op.UPSERT));

                    // Multi-hop check: project:p1 -> workspace:ws1 -> dept:child#member -> dept:root#member -> user:u1
                    CheckRequest req = CheckRequest.builder()
                            .tenantId("t1").objectType("project").objectId("p1").relation("can_read")
                            .subjectType("user").subjectId("u1").debugTrace(false).build();
                    assertThat(qry.check(req).isAllowed()).isTrue();
                    // Second check warms/hits L1 cache
                    assertThat(qry.check(req).getCacheTier()).isEqualTo("L1");

                    // Move u1 out of root dept — dept is a container so org_revision bumps and invalidates L1!
                    listener.onAdminDeptChanged(new AdminDeptChangedEvent("t1", "u1", "root", "other", AdminDeptChangedEvent.Op.UPSERT));
                    var afterMove = qry.check(req);
                    assertThat(afterMove.isAllowed()).isFalse();
                    assertThat(afterMove.getCacheTier()).isEqualTo("DB");

                    // Verify listRecent tuple filter and changelog audit
                    assertThat(tupleDao.listRecent("t1", "dept", "child", "parent", 50)).hasSize(1);
                    assertThat(changelogDao.listRecent("t1", 50)).hasSizeGreaterThanOrEqualTo(4);
                    assertThat(context.getBean(AuthzOrgSyncService.class)).isNotNull();
                });
    }

    private static void createH2Schema(JdbcTemplate jdbc) {
        jdbc.execute("""
                CREATE TABLE mate_authz_tenant_seq (
                  tenant_id VARCHAR(32) NOT NULL PRIMARY KEY,
                  global_revision BIGINT NOT NULL DEFAULT 0,
                  org_revision BIGINT NOT NULL DEFAULT 0,
                  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbc.execute("""
                CREATE TABLE mate_authz_model (
                  id VARCHAR(64) NOT NULL PRIMARY KEY,
                  tenant_id VARCHAR(32) NOT NULL DEFAULT '1',
                  model_version VARCHAR(32) NOT NULL,
                  dsl_text TEXT NOT NULL,
                  compiled_ast_json TEXT NOT NULL,
                  status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
                  remark VARCHAR(255),
                  created_by VARCHAR(64),
                  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                  UNIQUE (tenant_id, model_version)
                )
                """);
        jdbc.execute("""
                CREATE TABLE mate_authz_tuple (
                  id VARCHAR(64) NOT NULL PRIMARY KEY,
                  tenant_id VARCHAR(32) NOT NULL DEFAULT '1',
                  object_type VARCHAR(64) NOT NULL,
                  object_id VARCHAR(128) NOT NULL,
                  relation VARCHAR(64) NOT NULL,
                  subject_type VARCHAR(64) NOT NULL,
                  subject_id VARCHAR(128) NOT NULL,
                  subject_relation VARCHAR(64) NOT NULL DEFAULT '',
                  condition_name VARCHAR(64),
                  condition_context_json TEXT,
                  created_revision BIGINT NOT NULL DEFAULT 0,
                  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                  UNIQUE (tenant_id, object_type, object_id, relation, subject_type, subject_id, subject_relation)
                )
                """);
        jdbc.execute("""
                CREATE TABLE mate_authz_changelog (
                  id VARCHAR(64) NOT NULL PRIMARY KEY,
                  tenant_id VARCHAR(32) NOT NULL DEFAULT '1',
                  revision BIGINT NOT NULL,
                  op VARCHAR(16) NOT NULL,
                  object_type VARCHAR(64) NOT NULL,
                  object_id VARCHAR(128) NOT NULL,
                  relation VARCHAR(64) NOT NULL,
                  subject_type VARCHAR(64) NOT NULL,
                  subject_id VARCHAR(128) NOT NULL,
                  subject_relation VARCHAR(64) NOT NULL DEFAULT '',
                  condition_name VARCHAR(64),
                  operator_id VARCHAR(64),
                  trace_id VARCHAR(64),
                  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);
    }
}
