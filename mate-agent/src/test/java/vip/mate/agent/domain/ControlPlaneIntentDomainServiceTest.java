package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.service.ControlPlaneIntentDomainService;
import vip.mate.agent.types.enums.ToolRiskLevel;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ControlPlaneIntentDomainServiceTest {

    private final ControlPlaneIntentDomainService service = new ControlPlaneIntentDomainService();

    @Test
    void parsesCnEnIntentsAndClassifiesRiskLevels() {
        assertEquals("LIST_EXPERTS", service.parse("帮我列出专家").action());
        assertEquals(ToolRiskLevel.L0, service.parse("list skills").riskLevel());

        var sched = service.parse("创建定时任务 每日健康巡检");
        assertEquals("CREATE_SCHEDULE", sched.action());
        assertEquals(ToolRiskLevel.L1, sched.riskLevel());

        var doc = service.parse("新增知识库 网关 504 排障手册");
        assertEquals("CREATE_KNOWLEDGE", doc.action());
        assertEquals(ToolRiskLevel.L1, doc.riskLevel());
    }
}
