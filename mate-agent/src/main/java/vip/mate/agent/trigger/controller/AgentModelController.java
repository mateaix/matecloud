package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.LlmModelCommandService;
import vip.mate.agent.application.command.LlmModelCommandService.ActiveModelPoolView;
import vip.mate.agent.application.command.LlmModelCommandService.ChatTestCommand;
import vip.mate.agent.application.command.LlmModelCommandService.LlmProviderView;
import vip.mate.agent.application.command.LlmModelCommandService.SaveProviderCommand;
import vip.mate.agent.domain.model.valobj.LlmCompletionResult;
import vip.mate.agent.domain.model.valobj.LlmProviderPreset;
import vip.mate.agent.types.enums.LlmPurpose;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/models")
@RequiredArgsConstructor
public class AgentModelController {

    private final LlmModelCommandService service;

    @GetMapping("/presets")
    @SaCheckPermission(value = {"agent:model:list", "agent:chat:view", "agent:expert:list"}, mode = SaMode.OR)
    public Result<List<LlmProviderPreset>> presets() {
        return Result.ok(service.listPresets());
    }

    @GetMapping("/providers")
    @SaCheckPermission(value = {"agent:model:list", "agent:chat:view", "agent:expert:list"}, mode = SaMode.OR)
    public Result<List<LlmProviderView>> listProviders(@RequestParam(required = false) LlmPurpose purpose) {
        return Result.ok(service.listProviders(purpose));
    }

    @GetMapping("/active")
    @SaCheckPermission(value = {"agent:model:list", "agent:chat:view", "agent:expert:list"}, mode = SaMode.OR)
    public Result<ActiveModelPoolView> activePool() {
        return Result.ok(service.getActivePool());
    }

    @PostMapping("/providers")
    @SaCheckPermission("agent:model:edit")
    public Result<LlmProviderView> create(@RequestBody SaveProviderCommand cmd) {
        return Result.ok(service.createProvider(cmd));
    }

    @PutMapping("/providers/{id}")
    @SaCheckPermission("agent:model:edit")
    public Result<LlmProviderView> update(@PathVariable String id, @RequestBody SaveProviderCommand cmd) {
        return Result.ok(service.updateProvider(id, cmd));
    }

    @PutMapping("/providers/{id}/enabled")
    @SaCheckPermission("agent:model:edit")
    public Result<LlmProviderView> toggle(@PathVariable String id, @RequestParam boolean enabled) {
        return Result.ok(service.toggleEnabled(id, enabled));
    }

    @PutMapping("/providers/{id}/activate")
    @SaCheckPermission("agent:model:edit")
    public Result<LlmProviderView> activate(@PathVariable String id,
                                            @RequestParam(required = false) String model) {
        return Result.ok(service.activate(id, model));
    }

    @PostMapping("/providers/{id}/test")
    @SaCheckPermission("agent:model:edit")
    public Result<LlmProviderView> test(@PathVariable String id,
                                        @RequestParam(required = false) String model) {
        return Result.ok(service.testProvider(id, model));
    }

    @PostMapping("/providers/{id}/sync-models")
    @SaCheckPermission("agent:model:edit")
    public Result<LlmProviderView> syncModels(@PathVariable String id) {
        return Result.ok(service.syncModels(id));
    }

    @DeleteMapping("/providers/{id}")
    @SaCheckPermission("agent:model:edit")
    public Result<Void> delete(@PathVariable String id) {
        service.deleteProvider(id);
        return Result.ok();
    }

    @PostMapping("/chat-test")
    @SaCheckPermission(value = {"agent:model:edit", "agent:chat:view"}, mode = SaMode.OR)
    public Result<LlmCompletionResult> chatTest(@RequestBody ChatTestCommand cmd) {
        return Result.ok(service.chatTest(cmd));
    }
}
