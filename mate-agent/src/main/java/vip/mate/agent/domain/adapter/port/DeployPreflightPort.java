package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.valobj.PreflightCheckReport;

public interface DeployPreflightPort {
    PreflightCheckReport runPreflight(String serviceName, String targetVersion);
}
