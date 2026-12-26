package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.port.EdgeBridgePort;
import vip.mate.agent.domain.adapter.repository.IEdgeRunnerRepository;
import vip.mate.agent.domain.model.aggregate.EdgeRunnerNodeAggregate;
import vip.mate.agent.domain.model.valobj.BridgeDispatchRequest;
import vip.mate.agent.domain.model.valobj.BridgeDispatchResult;
import vip.mate.agent.domain.service.SandboxCommandPolicyService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.RunnerStatus;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EdgeBridgeCommandService {

    private final IEdgeRunnerRepository runnerRepository;
    private final EdgeBridgePort edgeBridgePort;
    private final SandboxCommandPolicyService policyService;

    public List<EdgeRunnerNodeAggregate> listNodes() {
        List<EdgeRunnerNodeAggregate> nodes = runnerRepository.findVisible(AgentAuthContext.currentTenantId());
        for (EdgeRunnerNodeAggregate n : nodes) {
            boolean connected = edgeBridgePort.isConnected(n.getNodeCode());
            if (!connected && n.getStatus() == RunnerStatus.ONLINE) {
                n.markOffline();
            }
        }
        return nodes;
    }

    public BridgeDispatchResult dispatchCommand(String nodeCode, String taskId, String command) {
        EdgeRunnerNodeAggregate.validateNodeCode(nodeCode);
        var args = policyService.tokenizeAndValidate(command);
        ToolRiskLevel risk = policyService.classifyCommand(args);
        if (risk == ToolRiskLevel.L2) {
            throw new BizException(AgentErrorCode.TOOL_REQUIRES_APPROVAL.getCode(),
                    "L2 command requires approval gate before edge dispatch: " + command);
        }
        BridgeDispatchRequest req = new BridgeDispatchRequest(
                "req-" + UUID.randomUUID().toString().substring(0, 12),
                nodeCode, taskId, command, Map.of("riskLevel", risk.name()), 30);
        return edgeBridgePort.dispatch(req);
    }

    @Transactional(rollbackFor = Exception.class)
    public EdgeRunnerNodeAggregate drainNode(String nodeCode) {
        EdgeRunnerNodeAggregate node = runnerRepository.findByNodeCode(nodeCode)
                .orElseThrow(() -> new BizException(AgentErrorCode.RUNNER_OFFLINE.getCode(),
                        "Unknown runner node: " + nodeCode));
        String tenantId = AgentAuthContext.currentTenantId();
        if (node.getTenantId() != null && !"0".equals(node.getTenantId()) && !node.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        node.drain();
        runnerRepository.update(node);
        return node;
    }
}
