package vip.mate.agent.domain.model.valobj;

import vip.mate.agent.types.enums.ImInboundChannel;

public record ImInboundEnvelope(
        ImInboundChannel channel,
        String externalMsgId,
        String senderId,
        String senderName,
        String chatId,
        String rawText
) {
}
