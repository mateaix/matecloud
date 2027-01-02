package vip.mate.starter.rebac.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import vip.mate.base.authz.ConsistencyLevel;

@Data
@ConfigurationProperties(prefix = "mate.rebac")
public class RebacProperties {

    private boolean enabled = false;
    private ConsistencyLevel defaultConsistency = ConsistencyLevel.MINIMIZE_LATENCY;
    private int listObjectsMaxLimit = 1000;
    private String failMode = "FAIL_CLOSED";
}
