package vip.mate.agent.domain.model.valobj;

import vip.mate.agent.types.enums.LlmProtocol;
import vip.mate.agent.types.enums.LlmPurpose;

import java.util.List;

public record LlmProviderPreset(
        String code,
        String name,
        String nameZh,
        String vendorGroup,
        LlmProtocol protocol,
        LlmPurpose purpose,
        String defaultBaseUrl,
        boolean apiKeyRequired,
        String apiKeyPrefix,
        String description,
        List<LlmModelItem> models
) {
}
