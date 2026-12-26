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
import vip.mate.agent.application.command.KnowledgeAndQuotaService;
import vip.mate.agent.application.command.KnowledgeAndQuotaService.CreateDocCommand;
import vip.mate.agent.application.command.KnowledgeAndQuotaService.UpdateQuotaCommand;
import vip.mate.agent.domain.model.aggregate.TenantQuotaAggregate;
import vip.mate.agent.domain.model.entity.KnowledgeDocEntity;
import vip.mate.agent.domain.model.valobj.KnowledgeSearchHit;
import vip.mate.agent.domain.model.valobj.TenantAuditReport;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/governance")
@RequiredArgsConstructor
public class AgentGovernanceController {

    private final KnowledgeAndQuotaService service;

    @GetMapping("/knowledge")
    @SaCheckPermission("agent:governance:view")
    public Result<List<KnowledgeDocEntity>> listDocs(@RequestParam(required = false) String category) {
        return Result.ok(service.listDocs(category));
    }

    @GetMapping("/knowledge/search")
    @SaCheckPermission("agent:chat:view")
    public Result<List<KnowledgeSearchHit>> search(@RequestParam String query,
                                                   @RequestParam(required = false) String category,
                                                   @RequestParam(defaultValue = "5") int topK) {
        return Result.ok(service.search(query, category, topK));
    }

    @PostMapping("/knowledge")
    @SaCheckPermission("agent:governance:view")
    public Result<KnowledgeDocEntity> createDoc(@RequestBody CreateDocCommand cmd) {
        return Result.ok(service.createDoc(cmd));
    }

    @DeleteMapping("/knowledge/{id}")
    @SaCheckPermission("agent:governance:view")
    public Result<Void> deleteDoc(@PathVariable String id) {
        service.deleteDoc(id);
        return Result.ok();
    }

    @GetMapping("/quota")
    @SaCheckPermission("agent:governance:view")
    public Result<TenantQuotaAggregate> quota() {
        return Result.ok(service.getOrCreateQuota(AgentAuthContext.currentTenantId()));
    }

    @PutMapping("/quota")
    @SaCheckPermission("agent:governance:view")
    public Result<TenantQuotaAggregate> updateQuota(@RequestBody UpdateQuotaCommand cmd) {
        return Result.ok(service.updateQuota(cmd));
    }

    @GetMapping("/audit")
    @SaCheckPermission("agent:governance:view")
    public Result<TenantAuditReport> audit() {
        return Result.ok(service.buildAuditReport(AgentAuthContext.currentTenantId()));
    }
}
