package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.valobj.AcpBackendInfo;
import vip.mate.agent.domain.model.valobj.AcpDelegateRequest;
import vip.mate.agent.domain.model.valobj.AcpDelegateResult;

import java.util.List;

public interface AcpDelegationPort {
    List<AcpBackendInfo> listBackends();
    AcpDelegateResult delegate(AcpDelegateRequest request);
}
