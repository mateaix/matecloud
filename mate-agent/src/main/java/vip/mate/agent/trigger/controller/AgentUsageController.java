package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.UsageAnalyticsCommandService;
import vip.mate.agent.application.command.UsageAnalyticsCommandService.RecordUsageCommand;
import vip.mate.agent.domain.model.entity.UsageLedgerEntry;
import vip.mate.agent.domain.model.valobj.UsageCostReport;
import vip.mate.base.result.Result;

@RestController
@RequestMapping("/api/v1/agent/usage")
@RequiredArgsConstructor
public class AgentUsageController {

    private final UsageAnalyticsCommandService service;

    @PostMapping("/record")
    @SaCheckPermission("agent:governance:view")
    public Result<UsageLedgerEntry> record(@RequestBody RecordUsageCommand cmd) {
        return Result.ok(service.record(cmd));
    }

    @GetMapping("/summary")
    @SaCheckPermission("agent:governance:view")
    public Result<UsageCostReport> summary() {
        return Result.ok(service.summary());
    }

    @GetMapping(value = "/export.csv", produces = "text/csv;charset=UTF-8")
    @SaCheckPermission("agent:governance:view")
    public ResponseEntity<String> exportCsv() {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header("Content-Disposition", "attachment; filename=\"agent-usage.csv\"")
                .body(service.exportCsv());
    }
}
