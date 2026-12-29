package vip.mate.agent.application.command;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import vip.mate.agent.domain.model.aggregate.AgentAttachmentAggregate;
import vip.mate.agent.domain.model.aggregate.AgentProjectAggregate;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.domain.model.aggregate.SkillPackageAggregate;
import vip.mate.agent.domain.model.entity.AgentSkillBindingEntity;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.KnowledgeSearchHit;
import vip.mate.agent.domain.model.valobj.MemoryRecallHit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Assembles live turn context (project workspace, skill templates, tiered memory,
 * knowledge RAG citations, default-open + selected MCP connectors with cached tool
 * schemas, and uploaded attachment snippets) for real multi-turn agent chat.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentContextAssemblerService {

    private static final int MAX_ATTACHMENT_CONTEXT_CHARS = 12000;
    private static final int MAX_TOOLS_PER_CONNECTOR_IN_PROMPT = 16;
    private static final TypeReference<List<ConnectorToolDescriptor>> TOOL_LIST_TYPE = new TypeReference<>() {};

    private final SkillPackageCommandService skillService;
    private final KnowledgeAndQuotaService knowledgeService;
    private final AgentMemoryCommandService memoryService;
    private final ConnectorCommandService connectorService;
    private final AgentProjectCommandService projectService;
    private final AgentAttachmentCommandService attachmentService;

    @Autowired(required = false)
    private ConnectorRuntimeService connectorRuntimeService;

    @Autowired(required = false)
    private ObjectMapper objectMapper;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TurnContextOptions(
            String modelCode,
            List<String> skillCodes,
            Boolean enableKnowledge,
            String knowledgeCategory,
            Boolean enableMemory,
            List<String> connectorIds,
            List<String> attachmentIds,
            String attachmentContext,
            String projectCode,
            Boolean enableTools
    ) {
        public static TurnContextOptions empty() {
            return new TurnContextOptions(null, List.of(), false, null, true, List.of(), List.of(), null, null, false);
        }
    }

    public record ActiveConnectorSummary(
            String id,
            String name,
            String kind,
            String transportType,
            boolean defaultOpen,
            int toolCount,
            List<String> toolNames,
            List<ConnectorToolDescriptor> toolDescriptors
    ) {
        public ActiveConnectorSummary(String id, String name, String kind, String transportType,
                                      boolean defaultOpen, int toolCount, List<String> toolNames) {
            this(id, name, kind, transportType, defaultOpen, toolCount, toolNames, List.of());
        }
    }

    public record AssembledContext(
            String extraSystemContext,
            String attachmentUserPrompt,
            List<KnowledgeSearchHit> knowledgeHits,
            List<MemoryRecallHit> memoryHits,
            List<String> activeSkillCodes,
            List<String> activeConnectorNames,
            List<ActiveConnectorSummary> activeConnectors
    ) {
        public AssembledContext(String extraSystemContext, String attachmentUserPrompt,
                                List<KnowledgeSearchHit> knowledgeHits, List<MemoryRecallHit> memoryHits,
                                List<String> activeSkillCodes, List<String> activeConnectorNames) {
            this(extraSystemContext, attachmentUserPrompt, knowledgeHits, memoryHits,
                    activeSkillCodes, activeConnectorNames, List.of());
        }

        public static AssembledContext empty() {
            return new AssembledContext("", "", List.of(), List.of(), List.of(), List.of(), List.of());
        }
    }

    public AssembledContext assemble(String agentCode, String taskId, String userText, TurnContextOptions options) {
        TurnContextOptions opts = options == null ? TurnContextOptions.empty() : options;
        StringBuilder sys = new StringBuilder();
        List<KnowledgeSearchHit> knowledgeHits = List.of();
        List<MemoryRecallHit> memoryHits = List.of();
        List<String> activeSkillCodes = new ArrayList<>();
        List<String> activeConnectorNames = new ArrayList<>();
        List<ActiveConnectorSummary> activeConnectors = new ArrayList<>();

        // 1. Project context
        if (opts.projectCode() != null && !opts.projectCode().isBlank()) {
            try {
                AgentProjectAggregate project = projectService.listProjects().stream()
                        .filter(p -> opts.projectCode().equalsIgnoreCase(p.getProjectCode()))
                        .findFirst().orElse(null);
                if (project != null) {
                    sys.append("## 当前协作项目\n");
                    sys.append("- 项目：").append(project.getName()).append(" (`").append(project.getProjectCode()).append("`)\n");
                    if (project.getRepoUrl() != null && !project.getRepoUrl().isBlank()) {
                        sys.append("- 仓库：").append(project.getRepoUrl()).append(" (默认分支 `")
                                .append(project.getDefaultBranch() == null ? "main" : project.getDefaultBranch()).append("`)\n");
                    }
                    if (project.getDescription() != null && !project.getDescription().isBlank()) {
                        sys.append("- 描述：").append(project.getDescription()).append("\n");
                    }
                    sys.append("\n");
                }
            } catch (Exception e) {
                log.debug("[mate-agent-ctx] project lookup skipped: {}", e.getMessage());
            }
        }

        // 2. Bound + turn-selected skill templates
        try {
            Set<String> codes = new LinkedHashSet<>();
            for (AgentSkillBindingEntity b : skillService.listAgentSkills(agentCode)) {
                if (b.getSkillCode() != null && !b.getSkillCode().isBlank()) {
                    codes.add(b.getSkillCode());
                }
            }
            if (opts.skillCodes() != null) {
                for (String c : opts.skillCodes()) {
                    if (c != null && !c.isBlank()) {
                        codes.add(c.trim());
                    }
                }
            }
            if (!codes.isEmpty()) {
                List<SkillPackageAggregate> allSkills = skillService.listSkills(null, null);
                StringBuilder skillBuf = new StringBuilder();
                for (SkillPackageAggregate s : allSkills) {
                    if (s.getEnabled() != null && s.getEnabled() == 0) {
                        continue;
                    }
                    if (codes.contains(s.getCode())) {
                        activeSkillCodes.add(s.getCode());
                        skillBuf.append("### 技能：").append(s.getName()).append(" (`").append(s.getCode()).append("`)\n");
                        if (s.getPromptTemplate() != null && !s.getPromptTemplate().isBlank()) {
                            skillBuf.append(s.getPromptTemplate().trim()).append("\n\n");
                        } else if (s.getDescription() != null && !s.getDescription().isBlank()) {
                            skillBuf.append(s.getDescription().trim()).append("\n\n");
                        }
                    }
                }
                if (!skillBuf.isEmpty()) {
                    sys.append("## 已挂载技能包\n").append(skillBuf);
                }
            }
        } catch (Exception e) {
            log.debug("[mate-agent-ctx] skill assembly skipped: {}", e.getMessage());
        }

        // 3. Tiered memory recall (enabled by default unless explicitly false)
        boolean recallMemory = opts.enableMemory() == null || Boolean.TRUE.equals(opts.enableMemory());
        if (recallMemory && userText != null && !userText.isBlank()) {
            try {
                memoryHits = memoryService.recall(agentCode, userText, 4);
                if (!memoryHits.isEmpty()) {
                    sys.append("## 召回的历史记忆\n");
                    for (MemoryRecallHit hit : memoryHits) {
                        sys.append("- [").append(hit.tier()).append("] **").append(hit.title()).append("**：")
                                .append(truncate(hit.content(), 320)).append("\n");
                    }
                    sys.append("\n");
                }
            } catch (Exception e) {
                log.debug("[mate-agent-ctx] memory recall skipped: {}", e.getMessage());
            }
        }

        // 4. Knowledge base RAG search
        if (Boolean.TRUE.equals(opts.enableKnowledge()) && userText != null && !userText.isBlank()) {
            try {
                knowledgeHits = knowledgeService.search(userText, opts.knowledgeCategory(), 4);
                if (!knowledgeHits.isEmpty()) {
                    sys.append("## 知识库参考资料（请在回答中引用相关标题）\n");
                    for (KnowledgeSearchHit hit : knowledgeHits) {
                        sys.append("- 《").append(hit.title()).append("》 [").append(hit.category())
                                .append(", 相关度=").append(String.format("%.2f", hit.score())).append("]：")
                                .append(truncate(hit.snippet(), 420)).append("\n");
                    }
                    sys.append("\n");
                }
            } catch (Exception e) {
                log.debug("[mate-agent-ctx] knowledge search skipped: {}", e.getMessage());
            }
        }

        // 5. Enabled connectors (merge turn-selected connectorIds + tenant-visible defaultOpen=1)
        try {
            Set<String> idSet = new LinkedHashSet<>();
            if (opts.connectorIds() != null) {
                for (String cid : opts.connectorIds()) {
                    if (cid != null && !cid.isBlank()) {
                        idSet.add(cid.trim());
                    }
                }
            }
            Map<String, ConnectorInstanceAggregate> matched = new LinkedHashMap<>();
            for (ConnectorInstanceAggregate c : connectorService.listAccessibleAggregates()) {
                if (!c.isEnabled()) {
                    continue;
                }
                boolean selected = idSet.contains(c.getId()) || idSet.contains(c.getKind()) || idSet.contains(c.getName());
                if (selected || c.isDefaultOpen()) {
                    matched.putIfAbsent(c.getId(), c);
                }
            }
            if (!matched.isEmpty()) {
                sys.append("## 已挂载外部连接器与 MCP 工具\n");
                sys.append("如需调用下列 MCP 工具，请单独输出一个 ```mcp_call 代码块，JSON 格式为：")
                        .append("`{\"connectorId\":\"<id>\",\"toolName\":\"<name>\",\"arguments\":{...}}`。\n\n");
                for (ConnectorInstanceAggregate c : matched.values()) {
                    String display = (c.getDisplayName() == null || c.getDisplayName().isBlank()) ? c.getName() : c.getDisplayName();
                    activeConnectorNames.add(display);
                    List<ConnectorToolDescriptor> allTools = resolveCachedTools(c);
                    List<String> allowlist = connectorService.allowedToolsFor(c);
                    List<ConnectorToolDescriptor> tools = allowlist.isEmpty()
                            ? allTools
                            : allTools.stream().filter(t -> allowlist.contains(t.name())).toList();
                    List<String> toolNames = tools.stream().map(ConnectorToolDescriptor::name).toList();
                    activeConnectors.add(new ActiveConnectorSummary(
                            c.getId(), display, c.getKind(),
                            c.getTransportType() == null ? "" : c.getTransportType().name(),
                            c.isDefaultOpen(), tools.size(), toolNames, tools
                    ));
                    sys.append("### ").append(display).append(" (`id=").append(c.getId())
                            .append("`, `kind=").append(c.getKind())
                            .append("`, `mode=").append(c.getMcpMode()).append("`")
                            .append(c.isDefaultOpen() ? ", 默认挂载" : "").append(")\n");
                    if (!tools.isEmpty()) {
                        int limit = Math.min(MAX_TOOLS_PER_CONNECTOR_IN_PROMPT, tools.size());
                        for (int i = 0; i < limit; i++) {
                            ConnectorToolDescriptor t = tools.get(i);
                            sys.append("- `").append(t.name()).append("` [").append(t.riskLevel()).append("]：")
                                    .append(truncate(t.description(), 140)).append("\n");
                        }
                        if (tools.size() > limit) {
                            sys.append("- ...其余 ").append(tools.size() - limit).append(" 个工具可通过 `/mcp` 调用\n");
                        }
                    } else {
                        sys.append("- 尚未缓存工具目录，可先在连接器工作台点击「探测」。\n");
                    }
                    sys.append("\n");
                }
            }
        } catch (Exception e) {
            log.debug("[mate-agent-ctx] connector assembly skipped: {}", e.getMessage());
        }

        // 6. Uploaded attachment content (appended to current user prompt)
        StringBuilder attachBuf = new StringBuilder();
        if (opts.attachmentIds() != null && !opts.attachmentIds().isEmpty()) {
            try {
                Set<String> attSet = new LinkedHashSet<>(opts.attachmentIds());
                List<AgentAttachmentAggregate> registered = attachmentService.list(taskId).stream()
                        .filter(a -> attSet.contains(a.getId()))
                        .toList();
                if (!registered.isEmpty()) {
                    attachBuf.append("\n\n[附件清单]\n");
                    for (AgentAttachmentAggregate a : registered) {
                        attachBuf.append("- ").append(a.getOriginalName())
                                .append(" (").append(a.getMimeType()).append(", ")
                                .append(a.getSizeBytes()).append(" bytes)\n");
                    }
                }
            } catch (Exception e) {
                log.debug("[mate-agent-ctx] attachment listing skipped: {}", e.getMessage());
            }
        }
        if (opts.attachmentContext() != null && !opts.attachmentContext().isBlank()) {
            String safeContent = opts.attachmentContext().trim();
            if (safeContent.length() > MAX_ATTACHMENT_CONTEXT_CHARS) {
                safeContent = safeContent.substring(0, MAX_ATTACHMENT_CONTEXT_CHARS) + "\n...(内容已截断)";
            }
            attachBuf.append("\n\n[附件内容摘录]\n").append(safeContent);
        }

        return new AssembledContext(
                sys.toString().trim(),
                attachBuf.toString(),
                knowledgeHits,
                memoryHits,
                activeSkillCodes,
                activeConnectorNames,
                activeConnectors
        );
    }

    private List<ConnectorToolDescriptor> resolveCachedTools(ConnectorInstanceAggregate c) {
        if (connectorRuntimeService != null) {
            List<ConnectorToolDescriptor> fast = connectorRuntimeService.listCachedToolsFast(c);
            if (!fast.isEmpty()) {
                return fast;
            }
        }
        String json = c.getCachedToolsJson();
        if (json == null || json.isBlank() || "[]".equals(json.trim())) {
            return List.of();
        }
        try {
            ObjectMapper om = objectMapper != null ? objectMapper : new ObjectMapper();
            List<ConnectorToolDescriptor> parsed = om.readValue(json, TOOL_LIST_TYPE);
            return parsed == null ? List.of() : parsed;
        } catch (Exception e) {
            return List.of();
        }
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max) + "...";
    }
}
