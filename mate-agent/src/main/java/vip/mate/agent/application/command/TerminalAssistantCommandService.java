package vip.mate.agent.application.command;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.ITerminalSessionRepository;
import vip.mate.agent.domain.model.aggregate.TerminalSessionAggregate;
import vip.mate.agent.domain.model.valobj.TerminalCommandAdvice;
import vip.mate.agent.domain.service.TerminalAssistantDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.TerminalSessionStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class TerminalAssistantCommandService {

    private static final int MAX_HISTORY = 200;

    private final ITerminalSessionRepository repository;
    private final TerminalAssistantDomainService domainService;
    private final ObjectMapper objectMapper;

    public record CreateTerminalCommand(String workspaceId, String title, String shellKind) {}
    public record RecordHistoryCommand(String command, int exitCode, String outputSummary) {}
    public record DiagnoseRequest(String command, String stderrText) {}

    public List<TerminalSessionAggregate> listSessions() {
        return repository.findByTenant(AgentAuthContext.currentTenantId());
    }

    public TerminalCommandAdvice analyzeCommand(String rawCommand) {
        return domainService.analyzeCommand(rawCommand);
    }

    public String diagnoseOutput(DiagnoseRequest req) {
        return domainService.diagnoseOutput(req.command(), req.stderrText());
    }

    @Transactional(rollbackFor = Exception.class)
    public TerminalSessionAggregate create(CreateTerminalCommand cmd) {
        TerminalSessionAggregate agg = TerminalSessionAggregate.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(AgentAuthContext.currentTenantId())
                .workspaceId(cmd.workspaceId())
                .title(cmd.title() == null || cmd.title().isBlank() ? "Terminal AI+ 会话" : cmd.title().trim())
                .shellKind(cmd.shellKind() == null || cmd.shellKind().isBlank() ? "sandbox" : cmd.shellKind().trim())
                .status(TerminalSessionStatus.OPEN)
                .historyJson("[]")
                .build();
        repository.save(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public TerminalSessionAggregate recordExecution(String sessionId, RecordHistoryCommand cmd) {
        TerminalSessionAggregate agg = mustOwn(sessionId);
        agg.ensureOpen();
        List<Map<String, Object>> history = parseHistory(agg.getHistoryJson());
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("ts", Instant.now().toString());
        entry.put("command", cmd.command());
        entry.put("exitCode", cmd.exitCode());
        String summary = cmd.outputSummary() == null ? "" : cmd.outputSummary();
        entry.put("outputSummary", summary.length() > 500 ? summary.substring(0, 500) : summary);
        history.add(entry);
        while (history.size() > MAX_HISTORY) {
            history.remove(0);
        }
        try {
            agg.setHistoryJson(objectMapper.writeValueAsString(history));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize terminal history", e);
        }
        repository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public TerminalSessionAggregate close(String id) {
        TerminalSessionAggregate agg = mustOwn(id);
        agg.close();
        repository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        mustOwn(id);
        repository.deleteById(id);
    }

    private List<Map<String, Object>> parseHistory(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return new ArrayList<>(objectMapper.readValue(json, new TypeReference<>() {}));
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private TerminalSessionAggregate mustOwn(String id) {
        TerminalSessionAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Terminal session not found"));
        if (!AgentAuthContext.currentTenantId().equals(agg.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }
}
