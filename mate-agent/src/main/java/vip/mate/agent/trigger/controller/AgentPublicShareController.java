package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaIgnore;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.TaskShareCommandService;
import vip.mate.agent.application.command.TaskShareCommandService.SharedTaskSnapshot;
import vip.mate.base.result.Result;

/**
 * Unauthenticated public endpoint serving strictly read-only, DLP-redacted session snapshots.
 */
@RestController
@RequestMapping("/api/v1/agent/public/shares")
@RequiredArgsConstructor
public class AgentPublicShareController {

    private final TaskShareCommandService shareService;

    @GetMapping("/{token}")
    @SaIgnore
    public Result<SharedTaskSnapshot> view(@PathVariable String token) {
        return Result.ok(shareService.getPublicSnapshot(token));
    }
}
