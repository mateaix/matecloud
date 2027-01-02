package vip.mate.system.authz.infrastructure.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Server-side properties bound to {@code mate.rebac.*}.
 */
@Data
@ConfigurationProperties(prefix = "mate.rebac")
public class AuthzServerProperties {

    private boolean enabled = false;
    private String zookieSecret = "";
    private List<String> containerTypes = List.of("tenant", "dept", "group", "workspace");
    private int maxDepth = 15;
    private int maxNodesVisited = 200;
    private int listObjectsMaxLimit = 1000;
    private int maxTuplesScanned = 5000;
    private boolean parallelFanoutEnabled = false;
    private int parallelFanoutMaxConcurrency = 32;
    private Cache cache = new Cache();

    @Data
    public static class Cache {
        private long l1MaxSize = 100_000L;
        private long l1TtlSeconds = 30L;
        private long l2TtlSeconds = 300L;
        private long objRevL1MaxSize = 500_000L;
        private long objRevTtlSeconds = 86_400L;
        private long subsetsTtlSeconds = 600L;
    }

    public boolean isContainerType(String objectType) {
        return objectType != null && containerTypes != null && containerTypes.contains(objectType);
    }
}
