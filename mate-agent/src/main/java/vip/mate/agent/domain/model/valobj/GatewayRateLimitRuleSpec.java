package vip.mate.agent.domain.model.valobj;

public record GatewayRateLimitRuleSpec(
        String service,
        boolean enabled,
        String key,
        int rate,
        int interval
) {
    public static GatewayRateLimitRuleSpec off(String service) {
        return new GatewayRateLimitRuleSpec(service, false, "IP", 100, 1);
    }
}
