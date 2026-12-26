package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.BridgeFederationCommandService;
import vip.mate.agent.application.command.BridgeFederationCommandService.BridgePeerView;
import vip.mate.agent.application.command.BridgeFederationCommandService.CreatePeerCommand;
import vip.mate.agent.application.command.BridgeFederationCommandService.FederatedRouteView;
import vip.mate.base.result.Result;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/agent/federation/peers")
@RequiredArgsConstructor
public class AgentBridgeFederationController {

    private final BridgeFederationCommandService service;

    @GetMapping
    @SaCheckPermission("agent:governance:view")
    public Result<List<BridgePeerView>> list() {
        return Result.ok(service.listPeers());
    }

    @PostMapping
    @SaCheckPermission("agent:governance:view")
    public Result<BridgePeerView> create(@RequestBody CreatePeerCommand cmd) {
        return Result.ok(service.createPeer(cmd));
    }

    @PostMapping("/{id}/pair")
    @SaCheckPermission("agent:governance:view")
    public Result<BridgePeerView> pair(@PathVariable String id, @RequestBody Map<String, String> body) {
        return Result.ok(service.pairPeer(id, body.getOrDefault("token", "")));
    }

    @PostMapping("/{id}/probe")
    @SaCheckPermission("agent:governance:view")
    public Result<BridgePeerView> probe(@PathVariable String id) {
        return Result.ok(service.probePeer(id));
    }

    @PostMapping("/{id}/connect")
    @SaCheckPermission("agent:governance:view")
    public Result<BridgePeerView> connect(@PathVariable String id) {
        return Result.ok(service.connectPeer(id));
    }

    @PostMapping("/{id}/disconnect")
    @SaCheckPermission("agent:governance:view")
    public Result<BridgePeerView> disconnect(@PathVariable String id) {
        return Result.ok(service.disconnectPeer(id));
    }

    @GetMapping("/resolve")
    @SaCheckPermission("agent:governance:view")
    public Result<FederatedRouteView> resolve(@RequestParam String federatedId) {
        return Result.ok(service.resolveFederatedTarget(federatedId));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:governance:view")
    public Result<Void> delete(@PathVariable String id) {
        service.deletePeer(id);
        return Result.ok();
    }
}
