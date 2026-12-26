package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.valobj.ImApprovalNotification;
import vip.mate.agent.domain.model.valobj.ImDispatchResult;
import vip.mate.agent.types.enums.ImChannelProvider;

import java.util.List;

public interface ImApprovalNotifierPort {
    List<ImChannelProvider> configuredProviders();
    List<ImDispatchResult> sendApprovalCard(ImApprovalNotification notification);
    String buildCardPayload(ImChannelProvider provider, ImApprovalNotification notification);
}
