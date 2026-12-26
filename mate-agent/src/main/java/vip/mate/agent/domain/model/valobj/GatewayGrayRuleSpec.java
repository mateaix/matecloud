package vip.mate.agent.domain.model.valobj;

import java.util.Map;

public record GatewayGrayRuleSpec(
        String service,
        String mode,
        String headerName,
        Map<String, Integer> weights,
        String fallbackVersion,
        boolean enabled
) {
    public static GatewayGrayRuleSpec off(String service) {
        return new GatewayGrayRuleSpec(service, "OFF", "X-Gray-Version", Map.of(), "", false);
    }
}
