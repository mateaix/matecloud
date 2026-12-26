package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.EdgeBridgeCommandService;
import vip.mate.agent.domain.model.aggregate.EdgeRunnerNodeAggregate;
import vip.mate.agent.domain.model.valobj.BridgeDispatchResult;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/bridge")
@RequiredArgsConstructor
public class AgentBridgeController {

    private final EdgeBridgeCommandService bridgeCommandService;

    public record DispatchRequest(String taskId, String command) {}

    @GetMapping("/nodes")
    @SaCheckPermission("agent:governance:view")
    public Result<List<EdgeRunnerNodeAggregate>> nodes() {
        return Result.ok(bridgeCommandService.listNodes());
    }

    @PostMapping("/nodes/{nodeCode}/dispatch")
    @SaCheckPermission("agent:chat:view")
    public Result<BridgeDispatchResult> dispatch(@PathVariable String nodeCode,
                                                 @RequestBody DispatchRequest req) {
        return Result.ok(bridgeCommandService.dispatchCommand(
                nodeCode, req == null ? null : req.taskId(), req == null ? "" : req.command()));
    }

    @PostMapping("/nodes/{nodeCode}/drain")
    @SaCheckPermission("agent:governance:view")
    public Result<EdgeRunnerNodeAggregate> drain(@PathVariable String nodeCode) {
        return Result.ok(bridgeCommandService.drainNode(nodeCode));
    }
}
