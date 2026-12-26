package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.application.command.SkillPackageCommandService.CreateSkillCommand;
import vip.mate.agent.domain.adapter.repository.IBrowserSessionRepository;
import vip.mate.agent.domain.model.aggregate.BrowserSessionAggregate;
import vip.mate.agent.domain.model.aggregate.SkillPackageAggregate;
import vip.mate.agent.domain.model.entity.BrowserActionEntity;
import vip.mate.agent.domain.service.BrowserScriptExportDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.BrowserActionType;
import vip.mate.agent.types.enums.BrowserSessionStatus;
import vip.mate.agent.types.enums.ResourceShareScope;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;

@Service
@RequiredArgsConstructor
public class BrowserSessionCommandService {

    private final IBrowserSessionRepository repository;
    private final BrowserScriptExportDomainService exportService;
    private final SkillPackageCommandService skillService;

    public record CreateBrowserSessionCommand(String taskId, String title, String startUrl,
                                              String cdpEndpoint, String viewport) {}

    public record AppendBrowserActionCommand(BrowserActionType actionType, String selector,
                                             String targetUrl, String inputValue, String note) {}

    public List<BrowserSessionAggregate> listSessions() {
        return repository.findByTenant(AgentAuthContext.currentTenantId());
    }

    public List<BrowserActionEntity> listActions(String sessionId) {
        mustOwn(sessionId);
        return repository.findActions(sessionId);
    }

    @Transactional(rollbackFor = Exception.class)
    public BrowserSessionAggregate create(CreateBrowserSessionCommand cmd) {
        exportService.validateHttpUrl(cmd.startUrl());
        BrowserSessionAggregate agg = BrowserSessionAggregate.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(AgentAuthContext.currentTenantId())
                .taskId(cmd.taskId())
                .title(cmd.title() == null || cmd.title().isBlank() ? "浏览器录制会话" : cmd.title().trim())
                .startUrl(cmd.startUrl().trim())
                .cdpEndpoint(cmd.cdpEndpoint())
                .status(BrowserSessionStatus.ACTIVE)
                .viewport(cmd.viewport() == null || cmd.viewport().isBlank() ? "1440x900" : cmd.viewport().trim())
                .build();
        repository.save(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public BrowserSessionAggregate toggleRecording(String id, boolean recording) {
        BrowserSessionAggregate agg = mustOwn(id);
        if (recording) agg.startRecording(); else agg.stopRecording();
        repository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public BrowserActionEntity appendAction(String sessionId, AppendBrowserActionCommand cmd) {
        mustOwn(sessionId);
        if (cmd.actionType() == BrowserActionType.NAVIGATE && cmd.targetUrl() != null && !cmd.targetUrl().isBlank()) {
            exportService.validateHttpUrl(cmd.targetUrl());
        }
        String masked = exportService.maskSensitiveInput(cmd.selector(), cmd.note(), cmd.inputValue());
        BrowserActionEntity action = BrowserActionEntity.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .sessionId(sessionId)
                .seqNo(repository.nextSeqNo(sessionId))
                .actionType(cmd.actionType() == null ? BrowserActionType.CLICK : cmd.actionType())
                .selector(cmd.selector())
                .targetUrl(cmd.targetUrl())
                .inputValueMasked(masked)
                .note(cmd.note())
                .build();
        repository.saveAction(action);
        return action;
    }

    public String exportScript(String sessionId) {
        BrowserSessionAggregate session = mustOwn(sessionId);
        return exportService.exportPlaywrightTypeScript(session, repository.findActions(sessionId));
    }

    @Transactional(rollbackFor = Exception.class)
    public SkillPackageAggregate exportAsSkill(String sessionId) {
        BrowserSessionAggregate session = mustOwn(sessionId);
        String md = exportService.exportSkillMarkdown(session, repository.findActions(sessionId));
        String code = "browser-" + session.getId().substring(Math.max(0, session.getId().length() - 8));
        return skillService.createSkill(new CreateSkillCommand(
                code, "浏览器回放：" + session.getTitle(), "1.0.0", "browser",
                "从 Browser AI+ 录制会话导出的自动化回放技能",
                md, "[]", ResourceShareScope.TENANT));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        mustOwn(id);
        repository.deleteById(id);
    }

    private BrowserSessionAggregate mustOwn(String id) {
        BrowserSessionAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Browser session not found"));
        if (!AgentAuthContext.currentTenantId().equals(agg.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }
}
