package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.AcpInboundServerService;
import vip.mate.agent.domain.model.aggregate.AcpInboundSessionAggregate;
import vip.mate.agent.domain.model.valobj.AcpJsonRpcModels.AcpJsonRpcRequest;
import vip.mate.agent.domain.model.valobj.AcpJsonRpcModels.AcpJsonRpcResponse;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/acp")
@RequiredArgsConstructor
public class AgentAcpInboundController {

    private final AcpInboundServerService service;

    @PostMapping("/inbound")
    @SaCheckPermission("agent:chat:view")
    public AcpJsonRpcResponse inbound(@RequestBody AcpJsonRpcRequest request) {
        return service.handle(request);
    }

    @GetMapping("/sessions")
    @SaCheckPermission("agent:governance:view")
    public Result<List<AcpInboundSessionAggregate>> sessions() {
        return Result.ok(service.listSessions());
    }
}
