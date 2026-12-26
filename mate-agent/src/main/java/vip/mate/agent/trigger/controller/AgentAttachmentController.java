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
import vip.mate.agent.application.command.AgentAttachmentCommandService;
import vip.mate.agent.application.command.AgentAttachmentCommandService.RegisterAttachmentCommand;
import vip.mate.agent.domain.model.aggregate.AgentAttachmentAggregate;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/attachments")
@RequiredArgsConstructor
public class AgentAttachmentController {

    private final AgentAttachmentCommandService service;

    @GetMapping
    @SaCheckPermission("agent:chat:view")
    public Result<List<AgentAttachmentAggregate>> list(@RequestParam(required = false) String taskId) {
        return Result.ok(service.list(taskId));
    }

    @PostMapping
    @SaCheckPermission("agent:chat:view")
    public Result<AgentAttachmentAggregate> register(@RequestBody RegisterAttachmentCommand cmd) {
        return Result.ok(service.register(cmd));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:chat:view")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok();
    }
}
