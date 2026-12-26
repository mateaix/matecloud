package vip.mate.agent.domain.model.valobj;

public record GatewayTimeoutRuleSpec(
        String service,
        boolean enabled,
        int connectTimeoutMs,
        int responseTimeoutMs
) {
    public static GatewayTimeoutRuleSpec off(String service) {
        return new GatewayTimeoutRuleSpec(service, false, 3000, 15000);
    }
}
