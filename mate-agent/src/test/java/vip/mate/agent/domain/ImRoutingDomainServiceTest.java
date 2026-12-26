package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.service.ImRoutingDomainService;
import vip.mate.agent.types.enums.ImInboundChannel;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImRoutingDomainServiceTest {

    private final ImRoutingDomainService service = new ImRoutingDomainService();

    @Test
    void parsesMentionsSlashesAndFallbackAcrossSevenChannels() {
        assertEquals(7, ImInboundChannel.values().length);
        assertEquals("ops-sre", service.resolveTargetAgent("@ops-sre 检查网关 504"));
        assertEquals("dev-coder", service.resolveTargetAgent("/dev-coder 补单元测试"));
        assertEquals(ImRoutingDomainService.DEFAULT_AGENT, service.resolveTargetAgent("今天巡检状态如何？"));
        assertEquals("FEISHU:m-123", service.dedupKey(ImInboundChannel.FEISHU, " m-123 "));
    }
}
