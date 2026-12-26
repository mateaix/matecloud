package vip.mate.agent.domain.model.valobj;

import vip.mate.agent.types.enums.ImChannelProvider;

public record ImDispatchResult(
        ImChannelProvider provider,
        boolean sent,
        boolean dryRun,
        String cardPayloadJson,
        String detail
) {
}
