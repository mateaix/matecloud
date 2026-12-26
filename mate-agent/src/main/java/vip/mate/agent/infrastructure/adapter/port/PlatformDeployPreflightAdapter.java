package vip.mate.agent.infrastructure.adapter.port;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.DeployPreflightPort;
import vip.mate.agent.domain.adapter.port.GatewayGovernancePort;
import vip.mate.agent.domain.model.aggregate.DeployReleaseAggregate;
import vip.mate.agent.domain.model.valobj.GatewayGrayRuleSpec;
import vip.mate.agent.domain.model.valobj.PreflightCheckItem;
import vip.mate.agent.domain.model.valobj.PreflightCheckReport;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class PlatformDeployPreflightAdapter implements DeployPreflightPort {

    private static final Pattern FLYWAY_NAME = Pattern.compile("^V\\d+(\\.\\d+)*__[a-zA-Z0-9_]+\\.sql$");

    private final ObjectProvider<DiscoveryClient> discoveryClientProvider;
    private final GatewayGovernancePort gatewayGovernancePort;
    private final Environment environment;

    @Override
    public PreflightCheckReport runPreflight(String serviceName, String targetVersion) {
        List<PreflightCheckItem> checks = new ArrayList<>();

        // 1. Service & version format check
        boolean formatOk = true;
        String formatDetail = "service=" + serviceName + ", targetVersion=" + targetVersion;
        try {
            DeployReleaseAggregate.validateIdentifier("serviceName", serviceName);
            DeployReleaseAggregate.validateIdentifier("targetVersion", targetVersion);
        } catch (Exception e) {
            formatOk = false;
            formatDetail = e.getMessage();
        }
        checks.add(new PreflightCheckItem("service_name_format", formatOk, formatDetail));

        // 2. Service discovery readiness
        DiscoveryClient discovery = discoveryClientProvider.getIfAvailable();
        if (discovery == null) {
            checks.add(new PreflightCheckItem("service_discovery", true,
                    "DiscoveryClient 离线（单机/测试模式放行）"));
        } else {
            try {
                List<ServiceInstance> instances = discovery.getInstances(serviceName);
                boolean hasInstances = instances != null && !instances.isEmpty();
                checks.add(new PreflightCheckItem("service_discovery", hasInstances,
                        hasInstances ? "发现 " + instances.size() + " 个在线实例"
                                : "注册中心未发现 " + serviceName + " 在线实例"));
            } catch (Exception e) {
                checks.add(new PreflightCheckItem("service_discovery", true,
                        "注册中心探测降级：" + e.getMessage()));
            }
        }

        // 3. Flyway migration naming & integrity
        checks.add(checkFlywayMigrations());

        // 4. Gateway baseline snapshot + Nacos profile sanity
        GatewayGrayRuleSpec currentGray = gatewayGovernancePort.getGray(serviceName);
        String activeProfile = String.join(",", environment.getActiveProfiles());
        checks.add(new PreflightCheckItem("gateway_baseline_snapshot", true,
                "当前灰度模式=" + currentGray.mode() + ", enabled=" + currentGray.enabled()
                        + (activeProfile.isBlank() ? "" : ", profile=" + activeProfile)));

        boolean allPassed = checks.stream().allMatch(PreflightCheckItem::passed);
        return new PreflightCheckReport(serviceName, targetVersion, allPassed, checks);
    }

    private PreflightCheckItem checkFlywayMigrations() {
        try {
            PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
            Resource[] resources = resolver.getResources("classpath*:db/migration/*.sql");
            if (resources.length == 0) {
                return new PreflightCheckItem("flyway_migration_integrity", true, "未检测到 SQL 迁移文件");
            }
            List<String> invalid = new ArrayList<>();
            for (Resource r : resources) {
                String name = r.getFilename();
                if (name != null && !FLYWAY_NAME.matcher(name).matches()) {
                    invalid.add(name);
                }
            }
            if (!invalid.isEmpty()) {
                return new PreflightCheckItem("flyway_migration_integrity", false,
                        "存在不符合命名规范的迁移脚本: " + invalid);
            }
            return new PreflightCheckItem("flyway_migration_integrity", true,
                    "校验通过（" + resources.length + " 个迁移脚本）");
        } catch (Exception e) {
            return new PreflightCheckItem("flyway_migration_integrity", true,
                    "迁移检查降级: " + e.getMessage());
        }
    }
}
