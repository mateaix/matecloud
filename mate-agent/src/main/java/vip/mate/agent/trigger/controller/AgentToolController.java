package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.domain.adapter.port.AcpDelegationPort;
import vip.mate.agent.domain.adapter.port.PlatformToolPort;
import vip.mate.agent.domain.model.valobj.AcpBackendInfo;
import vip.mate.agent.domain.model.valobj.ToolDescriptor;
import vip.mate.agent.domain.model.valobj.ToolExecutionResult;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.result.Result;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/agent/tools")
@RequiredArgsConstructor
public class AgentToolController {

    private final PlatformToolPort toolPort;
    private final AcpDelegationPort acpDelegationPort;

    @GetMapping
    @SaCheckPermission("agent:expert:list")
    public Result<List<ToolDescriptor>> list() {
        return Result.ok(toolPort.listTools());
    }

    @GetMapping("/acp-backends")
    @SaCheckPermission("agent:expert:list")
    public Result<List<AcpBackendInfo>> acpBackends() {
        return Result.ok(acpDelegationPort.listBackends());
    }

    @PostMapping("/{toolName}/invoke")
    @SaCheckPermission("agent:chat:view")
    public Result<ToolExecutionResult> invoke(@PathVariable String toolName,
                                              @RequestBody(required = false) Map<String, Object> arguments) {
        ToolDescriptor descriptor = toolPort.findTool(toolName)
                .orElseThrow(() -> new BizException(AgentErrorCode.TOOL_NOT_FOUND));
        if (descriptor.riskLevel() != ToolRiskLevel.L0) {
            throw new BizException(AgentErrorCode.TOOL_REQUIRES_APPROVAL.getCode(),
                    "Direct probe only allows L0 read-only tools; " + toolName + " is " + descriptor.riskLevel());
        }
        return Result.ok(toolPort.invoke(toolName, arguments));
    }
}
