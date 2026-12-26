package vip.mate.agent.infrastructure;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusInnerInterceptorAutoConfiguration;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;
import vip.mate.agent.infrastructure.dao.AgentMemoryDao;
import vip.mate.agent.infrastructure.dao.AgentProfileDao;
import vip.mate.agent.infrastructure.dao.AgentStepDao;
import vip.mate.agent.infrastructure.dao.AgentTaskDao;
import vip.mate.agent.infrastructure.dao.AgentWorkspaceDao;
import vip.mate.agent.infrastructure.dao.ApprovalGateDao;
import vip.mate.agent.infrastructure.dao.ConnectorInstanceDao;
import vip.mate.agent.infrastructure.dao.DeployReleaseDao;
import vip.mate.agent.infrastructure.dao.EdgeRunnerNodeDao;
import vip.mate.agent.infrastructure.dao.KnowledgeDocDao;
import vip.mate.agent.infrastructure.dao.ScheduledAgentTaskDao;
import vip.mate.agent.infrastructure.dao.SkillPackageDao;
import vip.mate.agent.infrastructure.dao.SreIncidentDao;
import vip.mate.agent.infrastructure.dao.TeamDelegationDao;
import vip.mate.agent.infrastructure.dao.TenantQuotaDao;
import vip.mate.agent.infrastructure.dao.po.AgentTaskPO;
import vip.mate.agent.infrastructure.dao.po.AgentWorkspacePO;
import vip.mate.agent.infrastructure.dao.po.ApprovalGatePO;
import vip.mate.agent.infrastructure.dao.po.DeployReleasePO;
import vip.mate.agent.infrastructure.dao.po.TeamDelegationPO;
import vip.mate.starter.ds.config.DataSourceAutoConfiguration;

import javax.sql.DataSource;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AgentPersistenceWiringTest {

    @Test
    void flywayMigrationsSeedProfilesAndDaosWork() {
        String url = "jdbc:h2:mem:agent_" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
        new ApplicationContextRunner()
                .withInitializer(context -> {
                    try {
                        new YamlPropertySourceLoader().load("defaults", new ClassPathResource("mate-defaults.yml"))
                                .forEach(source -> context.getEnvironment().getPropertySources().addLast(source));
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                })
                .withConfiguration(AutoConfigurations.of(
                        DataSourceAutoConfiguration.class,
                        MybatisPlusAutoConfiguration.class,
                        MybatisPlusInnerInterceptorAutoConfiguration.class))
                .withPropertyValues(
                        "spring.datasource.dynamic.enabled=false",
                        "spring.datasource.url=" + url,
                        "spring.datasource.driver-class-name=org.h2.Driver",
                        "spring.datasource.username=sa",
                        "spring.datasource.password=",
                        "spring.datasource.druid.initial-size=0")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    DataSource ds = context.getBean(DataSource.class);
                    Flyway.configure()
                            .dataSource(ds)
                            .locations("classpath:db/migration")
                            .load()
                            .migrate();

                    AgentProfileDao profileDao = context.getBean(AgentProfileDao.class);
                    assertThat(profileDao.selectCount(null)).isEqualTo(7);

                    AgentTaskDao taskDao = context.getBean(AgentTaskDao.class);
                    AgentTaskPO task = new AgentTaskPO();
                    task.setAgentId("agent-expert-ops-sre");
                    task.setAgentCode("ops-sre");
                    task.setAgentKind("EXPERT");
                    task.setTitle("Smoke check");
                    task.setGoal("Check health");
                    task.setMode("PLAN");
                    task.setHitlPolicy("PLAN_FIRST");
                    task.setStatus("PLANNING");
                    assertThat(taskDao.insert(task)).isEqualTo(1);
                    assertThat(task.getId()).isNotBlank();

                    assertThat(context.getBean(AgentStepDao.class).selectCount(null)).isZero();

                    ApprovalGateDao approvalDao = context.getBean(ApprovalGateDao.class);
                    ApprovalGatePO gate = new ApprovalGatePO();
                    gate.setTaskId(task.getId());
                    gate.setToolName("gateway_gray_apply");
                    gate.setRiskLevel("L2");
                    gate.setTitle("Apply gray");
                    gate.setStatus("PENDING");
                    assertThat(approvalDao.insert(gate)).isEqualTo(1);

                    AgentWorkspaceDao wsDao = context.getBean(AgentWorkspaceDao.class);
                    AgentWorkspacePO ws = new AgentWorkspacePO();
                    ws.setTenantId("0");
                    ws.setTaskId(task.getId());
                    ws.setBranchName("agent/" + task.getId());
                    ws.setBaseRef("HEAD");
                    ws.setStatus("READY");
                    ws.setHandoffStatus("AGENT_CONTROL");
                    assertThat(wsDao.insert(ws)).isEqualTo(1);
                    assertThat(ws.getId()).isNotBlank();

                    TeamDelegationDao delDao = context.getBean(TeamDelegationDao.class);
                    TeamDelegationPO del = new TeamDelegationPO();
                    del.setTenantId("0");
                    del.setTaskId(task.getId());
                    del.setMemberCode("ops-sre");
                    del.setMemberThreadId(task.getId() + "::ops-sre");
                    del.setWorkspaceId(ws.getId());
                    del.setAcpBackend("BUILTIN");
                    del.setStatus("SUCCEEDED");
                    assertThat(delDao.insert(del)).isEqualTo(1);
                    assertThat(delDao.selectCount(null)).isEqualTo(1);

                    DeployReleaseDao releaseDao = context.getBean(DeployReleaseDao.class);
                    DeployReleasePO rel = new DeployReleasePO();
                    rel.setTenantId("0");
                    rel.setServiceName("mate-system");
                    rel.setTargetVersion("v2");
                    rel.setStableVersion("v1");
                    rel.setCanaryWeight(10);
                    rel.setStatus("WAITING_APPROVAL");
                    rel.setSloErrorRateMax(0.02);
                    rel.setSloP99MsMax(500.0);
                    rel.setObservationWindowSec(300);
                    assertThat(releaseDao.insert(rel)).isEqualTo(1);
                    assertThat(releaseDao.selectCount(null)).isEqualTo(1);

                    // V1.0.5 seeded runbooks + default tenant quota
                    assertThat(context.getBean(KnowledgeDocDao.class).selectCount(null)).isEqualTo(3);
                    assertThat(context.getBean(TenantQuotaDao.class).selectCount(null)).isEqualTo(1);
                    assertThat(context.getBean(EdgeRunnerNodeDao.class).selectCount(null)).isZero();
                    assertThat(context.getBean(SreIncidentDao.class).selectCount(null)).isZero();
                    assertThat(context.getBean(ScheduledAgentTaskDao.class).selectCount(null)).isEqualTo(1);
                    assertThat(context.getBean(AgentMemoryDao.class).selectCount(null)).isEqualTo(2);
                    assertThat(context.getBean(SkillPackageDao.class).selectCount(null)).isEqualTo(4);
                    assertThat(context.getBean(ConnectorInstanceDao.class).selectCount(null)).isZero();
                });
    }
}
