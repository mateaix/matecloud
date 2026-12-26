package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.SecurityAuditCommandService;
import vip.mate.agent.application.command.SecurityAuditCommandService.PostureCheck;
import vip.mate.agent.application.command.SecurityAuditCommandService.RecordAuditCommand;
import vip.mate.agent.domain.model.aggregate.SecurityAuditAggregate;
import vip.mate.agent.domain.model.valobj.DlpRedactionResult;
import vip.mate.base.result.Result;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/agent/security")
@RequiredArgsConstructor
public class AgentSecurityAuditController {

    private final SecurityAuditCommandService service;

    @PostMapping("/dlp/redact")
    @SaCheckPermission("agent:governance:view")
    public Result<DlpRedactionResult> redact(@RequestBody Map<String, String> body) {
        return Result.ok(service.redactPreview(body.getOrDefault("text", "")));
    }

    @PostMapping("/audit")
    @SaCheckPermission("agent:governance:view")
    public Result<SecurityAuditAggregate> recordAudit(@RequestBody RecordAuditCommand cmd) {
        return Result.ok(service.recordAudit(cmd));
    }

    @GetMapping("/audit")
    @SaCheckPermission("agent:governance:view")
    public Result<List<SecurityAuditAggregate>> listAudit(@RequestParam(defaultValue = "50") int limit) {
        return Result.ok(service.listAuditLogs(limit));
    }

    @GetMapping("/posture")
    @SaCheckPermission("agent:governance:view")
    public Result<List<PostureCheck>> posture() {
        return Result.ok(service.computeSecurityPosture());
    }
}
