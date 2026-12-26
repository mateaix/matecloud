package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.aggregate.BridgePeerAggregate;
import vip.mate.agent.domain.model.valobj.BridgeAgentRef;
import vip.mate.agent.domain.service.BridgeFederationDomainService;
import vip.mate.agent.types.enums.BridgePeerStatus;
import vip.mate.base.exception.BizException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BridgeFederationDomainServiceTest {

    private final BridgeFederationDomainService service = new BridgeFederationDomainService();

    @Test
    void parsesAndFormatsOctopFederatedAgentIds() {
        String id = service.formatFederatedId("prod-bj", "sre-oncall");
        assertEquals("bridge:prod-bj:sre-oncall", id);
        assertTrue(service.isFederatedId(id));
        assertFalse(service.isFederatedId("dev-coder"));

        BridgeAgentRef ref = service.parseFederatedId(id);
        assertEquals("prod-bj", ref.peerCode());
        assertEquals("sre-oncall", ref.remoteAgentId());

        assertThrows(BizException.class, () -> service.parseFederatedId("bridge:onlyone"));
        assertThrows(BizException.class, () -> service.parseFederatedId("bridge:bad/peer:agent"));
        assertThrows(BizException.class, () -> service.parseFederatedId("local:a:b"));
    }

    @Test
    void validatesTunnelFrameAndPeerTransitions() {
        service.validateTunnelFrame("POST", "/api/v1/agent/tasks");
        assertThrows(BizException.class, () -> service.validateTunnelFrame("TRACE", "/api/v1/agent/tasks"));
        assertThrows(BizException.class, () -> service.validateTunnelFrame("GET", "/api/v1/agent/../system/users"));

        BridgePeerAggregate pending = BridgePeerAggregate.create(
                "1", "0", "sh-edge", "Shanghai Edge", "https://edge.example.com", "");
        assertEquals(BridgePeerStatus.PENDING, pending.getStatus());
        assertThrows(BizException.class, pending::markConnected);

        pending.markPaired("v1:cipher");
        assertEquals(BridgePeerStatus.PAIRED, pending.getStatus());
        pending.markConnected();
        assertEquals(BridgePeerStatus.CONNECTED, pending.getStatus());
        pending.markDisconnected();
        assertEquals(BridgePeerStatus.DISCONNECTED, pending.getStatus());
    }
}
