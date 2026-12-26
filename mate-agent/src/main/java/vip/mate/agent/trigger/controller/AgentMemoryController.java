package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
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
import vip.mate.agent.application.command.AgentMemoryCommandService;
import vip.mate.agent.application.command.AgentMemoryCommandService.CreateMemoryCommand;
import vip.mate.agent.application.command.AgentMemoryCommandService.PortableMemoryBundle;
import vip.mate.agent.domain.model.aggregate.AgentMemoryAggregate;
import vip.mate.agent.domain.model.valobj.MemoryRecallHit;
import vip.mate.agent.types.enums.MemoryTier;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/memories")
@RequiredArgsConstructor
public class AgentMemoryController {

    private final AgentMemoryCommandService service;

    @GetMapping
    @SaCheckPermission("agent:governance:view")
    public Result<List<AgentMemoryAggregate>> list(
            @RequestParam(required = false) String agentCode,
            @RequestParam(required = false) MemoryTier tier) {
        return Result.ok(service.list(agentCode, tier));
    }

    @GetMapping("/recall")
    @SaCheckPermission("agent:chat:view")
    public Result<List<MemoryRecallHit>> recall(
            @RequestParam(required = false) String agentCode,
            @RequestParam(defaultValue = "") String query,
            @RequestParam(defaultValue = "5") int topK) {
        return Result.ok(service.recall(agentCode, query, topK));
    }

    @PostMapping
    @SaCheckPermission("agent:governance:view")
    public Result<AgentMemoryAggregate> create(@RequestBody CreateMemoryCommand cmd) {
        return Result.ok(service.create(cmd));
    }

    @PutMapping("/{id}/pin")
    @SaCheckPermission("agent:governance:view")
    public Result<AgentMemoryAggregate> pin(@PathVariable String id,
                                            @RequestParam boolean pinned) {
        return Result.ok(service.pin(id, pinned));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:governance:view")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok();
    }

    @GetMapping("/export")
    @SaCheckPermission("agent:governance:view")
    public Result<PortableMemoryBundle> exportBundle(@RequestParam(required = false) String agentCode) {
        return Result.ok(service.exportBundle(agentCode));
    }

    @PostMapping("/import")
    @SaCheckPermission("agent:governance:view")
    public Result<Integer> importBundle(@RequestParam(required = false) String agentCode,
                                        @RequestBody List<CreateMemoryCommand> items) {
        return Result.ok(service.importBundle(agentCode, items));
    }
}
