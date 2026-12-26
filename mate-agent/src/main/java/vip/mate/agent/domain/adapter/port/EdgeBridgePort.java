package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.valobj.BridgeDispatchRequest;
import vip.mate.agent.domain.model.valobj.BridgeDispatchResult;

import java.util.List;

public interface EdgeBridgePort {
    boolean isConnected(String nodeCode);
    List<String> connectedNodes();
    BridgeDispatchResult dispatch(BridgeDispatchRequest request);
}
