package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IImInboundMessageRepository;
import vip.mate.agent.domain.model.aggregate.ImInboundMessageAggregate;
import vip.mate.agent.domain.model.valobj.ImInboundEnvelope;
import vip.mate.agent.domain.service.ImRoutingDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.ImInboundChannel;
import vip.mate.agent.types.enums.ImInboundStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ImInboundGatewayCommandService {

    private final IImInboundMessageRepository repository;
    private final ImRoutingDomainService routingService;

    @Value("${mate.agent.im.inbound-webhook-token:}")
    private String webhookToken = "";

    public List<ImInboundMessageAggregate> list(int limit) {
        return repository.findByTenant(AgentAuthContext.currentTenantId(), limit);
    }

    @Transactional(rollbackFor = Exception.class)
    public ImInboundMessageAggregate ingestFromWebhook(ImInboundChannel channel, String providedToken,
                                                       ImInboundEnvelope envelope) {
        if (webhookToken == null || webhookToken.isBlank() || providedToken == null
                || !MessageDigest.isEqual(webhookToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new BizException(AgentErrorCode.WEBHOOK_UNAUTHORIZED);
        }
        return persistAndRoute(channel, envelope, "0");
    }

    @Transactional(rollbackFor = Exception.class)
    public ImInboundMessageAggregate simulate(ImInboundChannel channel, ImInboundEnvelope envelope) {
        return persistAndRoute(channel, envelope, AgentAuthContext.currentTenantId());
    }

    private ImInboundMessageAggregate persistAndRoute(ImInboundChannel channel, ImInboundEnvelope env, String tenantId) {
        String extId = (env.externalMsgId() == null || env.externalMsgId().isBlank())
                ? SnowflakeUtil.newSnowflakeId() : env.externalMsgId().trim();
        Optional<ImInboundMessageAggregate> dup = repository.findByChannelAndExternalId(channel, extId);
        if (dup.isPresent()) {
            return dup.get();
        }
        String targetAgent = routingService.resolveTargetAgent(env.rawText());
        ImInboundMessageAggregate msg = ImInboundMessageAggregate.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(tenantId)
                .channel(channel)
                .externalMsgId(extId)
                .senderId(env.senderId())
                .senderName(env.senderName())
                .chatId(env.chatId())
                .rawText(env.rawText() == null ? "" : env.rawText())
                .routedAgentCode(targetAgent)
                .status(ImInboundStatus.ROUTED)
                .build();
        repository.save(msg);
        return msg;
    }
}
