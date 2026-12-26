package vip.mate.agent.application;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import vip.mate.agent.application.command.ImInboundGatewayCommandService;
import vip.mate.agent.domain.adapter.repository.IImInboundMessageRepository;
import vip.mate.agent.domain.model.aggregate.ImInboundMessageAggregate;
import vip.mate.agent.domain.model.valobj.ImInboundEnvelope;
import vip.mate.agent.domain.service.ImRoutingDomainService;
import vip.mate.agent.types.enums.ImInboundChannel;
import vip.mate.base.exception.BizException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ImInboundGatewayCommandServiceTest {

    @Test
    void failsClosedOnMissingOrWrongTokenAndDeduplicatesValidMessages() {
        IImInboundMessageRepository repo = mock(IImInboundMessageRepository.class);
        ImInboundGatewayCommandService svc = new ImInboundGatewayCommandService(repo, new ImRoutingDomainService());
        ImInboundEnvelope env = new ImInboundEnvelope(
                ImInboundChannel.FEISHU, "msg-001", "u1", "Alice", "c1", "@ops-sre check 504");

        // Blank server token must fail closed
        assertThrows(BizException.class, () -> svc.ingestFromWebhook(ImInboundChannel.FEISHU, "any", env));

        ReflectionTestUtils.setField(svc, "webhookToken", "secret-token-123");
        assertThrows(BizException.class, () -> svc.ingestFromWebhook(ImInboundChannel.FEISHU, "wrong", env));

        when(repo.findByChannelAndExternalId(ImInboundChannel.FEISHU, "msg-001")).thenReturn(Optional.empty());
        ImInboundMessageAggregate first = svc.ingestFromWebhook(ImInboundChannel.FEISHU, "secret-token-123", env);
        assertEquals("ops-sre", first.getRoutedAgentCode());
        verify(repo, times(1)).save(any());

        when(repo.findByChannelAndExternalId(ImInboundChannel.FEISHU, "msg-001")).thenReturn(Optional.of(first));
        ImInboundMessageAggregate dup = svc.ingestFromWebhook(ImInboundChannel.FEISHU, "secret-token-123", env);
        assertEquals(first.getId(), dup.getId());
        verify(repo, times(1)).save(any());
    }
}
