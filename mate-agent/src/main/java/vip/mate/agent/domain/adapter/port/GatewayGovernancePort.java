package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.valobj.GatewayGrayRuleSpec;
import vip.mate.agent.domain.model.valobj.GatewayRateLimitRuleSpec;
import vip.mate.agent.domain.model.valobj.GatewayTimeoutRuleSpec;

public interface GatewayGovernancePort {
    GatewayGrayRuleSpec getGray(String service);
    void saveGray(GatewayGrayRuleSpec rule);
    GatewayRateLimitRuleSpec getRateLimit(String service);
    void saveRateLimit(GatewayRateLimitRuleSpec rule);
    GatewayTimeoutRuleSpec getTimeout(String service);
    void saveTimeout(GatewayTimeoutRuleSpec rule);
}
