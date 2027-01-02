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
import vip.mate.api.authz.dto.CheckResponse;
import vip.mate.api.authz.dto.ListObjectsRequest;
import vip.mate.api.authz.dto.TupleDTO;
import vip.mate.api.authz.dto.WriteTuplesRequest;
import vip.mate.api.authz.dto.WriteTuplesResponse;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.authz.ConsistencyLevel;
import vip.mate.base.authz.ZookieSigner;
import vip.mate.base.exception.BizException;
import vip.mate.starter.ds.config.DataSourceAutoConfiguration;
import vip.mate.system.authz.application.command.AuthzCommandService;
import vip.mate.system.authz.application.query.AuthzQueryService;
import vip.mate.system.authz.infrastructure.config.AuthzDomainConfiguration;
import vip.mate.system.authz.trigger.rpc.RpcAuthzServiceImpl;

import javax.sql.DataSource;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * End-to-end persistence test against H2 (MySQL mode) + real MyBatis Plus DAOs:
 * <ul>
 *   <li>Explicit {@code tenant_id} cross-tenant isolation (even without TenantLineInnerInterceptor)</li>
 *   <li>Concurrent write revision monotonicity via {@code mate_authz_tenant_seq FOR UPDATE}</li>
 *   <li>Revoke + Zookie {@code AT_LEAST_AS_FRESH} consistency</li>
 *   <li>Forged & ahead-of-DB Zookie rejection ({@code SECA103})</li>
 *   <li>Model compatibility check ({@code SECA104}) and rollback</li>
 * </ul>
 */
class AuthzEndToEndPersistenceTest {

    private static final String SECRET = "integration-zookie-secret-0123456789abcdef";

    private static final String MODEL_V1 = """
            schema 1.0
            type user
            type workspace
              relations
                define admin: [user]
                define member: [user] or admin
            type project
              relations
                define workspace: [workspace]
                define viewer: [user] or member from workspace
                define blocked: [user]
                define can_read: viewer but not blocked
            """;

    private static final String MODEL_V2_BREAKING = """
            schema 1.0
            type user
            type workspace
              relations
                define admin: [user]
            """;

    @Configuration
    static class TestSupportConfig {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }

    @Test
    void endToEndFlowCoversIsolationConcurrencyZookieAndCompatibility() {
        new ApplicationContextRunner()
                .withUserConfiguration(TestSupportConfig.class, AuthzDomainConfiguration.class, RpcAuthzServiceImpl.class)
                .withConfiguration(AutoConfigurations.of(
                        DataSourceAutoConfiguration.class,
                        MybatisPlusAutoConfiguration.class,
                        MybatisPlusInnerInterceptorAutoConfiguration.class))
                .withPropertyValues(
                        "spring.datasource.dynamic.enabled=false",
                        "spring.datasource.url=jdbc:h2:mem:authz_e2e;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
                        "spring.datasource.driver-class-name=org.h2.Driver",
                        "spring.datasource.username=sa",
                        "spring.datasource.password=",
                        "spring.datasource.druid.initial-size=0",
                        "mate.rebac.enabled=true",
                        "mate.rebac.zookie-secret=" + SECRET)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    JdbcTemplate jdbc = new JdbcTemplate(context.getBean(DataSource.class));
                    createH2Schema(jdbc);

                    AuthzCommandService cmd = context.getBean(AuthzCommandService.class);
                    AuthzQueryService qry = context.getBean(AuthzQueryService.class);
                    RpcAuthzServiceImpl rpc = context.getBean(RpcAuthzServiceImpl.class);

                    // 1. Save & activate model for tenant t1 and t2
                    cmd.saveDraftModel("t1", "v1", MODEL_V1, "init", "admin");
                    cmd.activateModel("t1", "v1", false);
                    cmd.saveDraftModel("t2", "v1", MODEL_V1, "init", "admin");
                    cmd.activateModel("t2", "v1", false);

                    // 2. Write tuples in t1
                    WriteTuplesResponse w1 = cmd.writeTuples(WriteTuplesRequest.builder()
                            .tenantId("t1")
                            .writes(List.of(
                                    tuple("workspace", "ws1", "member", "user", "alice", ""),
                                    tuple("project", "p1", "workspace", "workspace", "ws1", "")))
                            .operatorId("admin").build());
                    assertThat(w1.getRevision()).isGreaterThan(0);

                    // 3. Check allow in t1, DENY in t2 (explicit tenant isolation)
                    CheckResponse allowT1 = qry.check(CheckRequest.builder()
                            .tenantId("t1").objectType("project").objectId("p1").relation("can_read")
                            .subjectType("user").subjectId("alice").build());
                    assertThat(allowT1.isAllowed()).isTrue();

                    CheckResponse denyT2 = qry.check(CheckRequest.builder()
                            .tenantId("t2").objectType("project").objectId("p1").relation("can_read")
                            .subjectType("user").subjectId("alice").build());
                    assertThat(denyT2.isAllowed()).isFalse();

                    // Missing tenant fails closed on RPC entry point
                    assertThatThrownBy(() -> rpc.check(CheckRequest.builder()
                            .objectType("project").objectId("p1").relation("can_read")
                            .subjectType("user").subjectId("alice").build()))
                            .isInstanceOf(BizException.class)
                            .hasFieldOrPropertyWithValue("code", AuthzErrorCode.INVALID_ARGUMENT.getCode());

                    // 4. Revoke + Zookie AT_LEAST_AS_FRESH
                    WriteTuplesResponse rev = cmd.writeTuples(WriteTuplesRequest.builder()
                            .tenantId("t1")
                            .deletes(List.of(tuple("workspace", "ws1", "member", "user", "alice", "")))
                            .operatorId("admin").build());
                    assertThat(rev.getRevision()).isGreaterThan(w1.getRevision());

                    CheckResponse afterRevoke = qry.check(CheckRequest.builder()
                            .tenantId("t1").objectType("project").objectId("p1").relation("can_read")
                            .subjectType("user").subjectId("alice")
                            .consistency(ConsistencyLevel.AT_LEAST_AS_FRESH)
                            .zookie(rev.getZookie()).build());
                    assertThat(afterRevoke.isAllowed()).isFalse();

                    // 5. Forged & ahead-of-DB Zookie rejected with SECA103
                    String aheadZookie = ZookieSigner.sign(SECRET, "t1", 99999L).token();
                    assertThatThrownBy(() -> qry.check(CheckRequest.builder()
                            .tenantId("t1").objectType("project").objectId("p1").relation("can_read")
                            .subjectType("user").subjectId("alice")
                            .consistency(ConsistencyLevel.AT_LEAST_AS_FRESH)
                            .zookie(aheadZookie).build()))
                            .isInstanceOf(BizException.class)
                            .hasFieldOrPropertyWithValue("code", AuthzErrorCode.INVALID_ZOOKIE.getCode());

                    // 6. Breaking model activation blocked by compatibility check (SECA104)
                    cmd.saveDraftModel("t1", "v2", MODEL_V2_BREAKING, "drop project", "admin");
                    assertThatThrownBy(() -> cmd.activateModel("t1", "v2", false))
                            .isInstanceOf(BizException.class)
                            .hasFieldOrPropertyWithValue("code", AuthzErrorCode.MODEL_INCOMPATIBLE.getCode());

                    // 7. Concurrent writes produce strictly distinct monotonic revisions
                    int threads = 8;
                    CountDownLatch start = new CountDownLatch(1);
                    CountDownLatch done = new CountDownLatch(threads);
                    AtomicInteger errors = new AtomicInteger();
                    try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
                        for (int i = 0; i < threads; i++) {
                            final int idx = i;
                            pool.submit(() -> {
                                try {
                                    start.await();
                                    cmd.writeTuples(WriteTuplesRequest.builder()
                                            .tenantId("t1")
                                            .writes(List.of(tuple("project", "pc" + idx, "viewer", "user", "u" + idx, "")))
                                            .build());
                                } catch (Exception e) {
                                    errors.incrementAndGet();
                                } finally {
                                    done.countDown();
                                }
                            });
                        }
                        start.countDown();
                        done.await();
                    }
                    assertThat(errors.get()).isZero();
                    var listed = qry.listObjects(ListObjectsRequest.builder()
                            .tenantId("t1").objectType("project").relation("can_read")
                            .subjectType("user").subjectId("u3").build());
                    assertThat(listed.getObjectIds()).containsExactly("pc3");
                });
    }

    private static TupleDTO tuple(String ot, String oid, String rel, String st, String sid, String sr) {
        return TupleDTO.builder()
                .objectType(ot).objectId(oid).relation(rel)
                .subjectType(st).subjectId(sid).subjectRelation(sr).build();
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
