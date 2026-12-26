package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.ImInboundChannel;
import vip.mate.agent.types.enums.ImInboundStatus;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImInboundMessageAggregate {
    private String id;
    private String tenantId;
    private ImInboundChannel channel;
    private String externalMsgId;
    private String senderId;
    private String senderName;
    private String chatId;
    private String rawText;
    private String routedAgentCode;
    private String linkedTaskId;
    private ImInboundStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
