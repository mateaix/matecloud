package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.valobj.SloMetricsSnapshot;

public interface PrometheusObservationPort {
    SloMetricsSnapshot queryServiceSlo(String serviceName, String window);
}
