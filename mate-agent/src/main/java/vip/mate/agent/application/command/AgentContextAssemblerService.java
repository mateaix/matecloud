package vip.mate.agent.application.command;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vip.mate.agent.application.command.ConnectorCommandService.ConnectorInstanceView;
import vip.mate.agent.domain.model.aggregate.AgentAttachmentAggregate;
import vip.mate.agent.domain.model.aggregate.AgentProjectAggregate;
import vip.mate.agent.domain.model.aggregate.SkillPackageAggregate;
import vip.mate.agent.domain.model.entity.AgentSkillBindingEntity;
import vip.mate.agent.domain.model.valobj.KnowledgeSearchHit;
import vip.mate.agent.domain.model.valobj.MemoryRecallHit;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Assembles live turn context (project workspace, skill templates, tiered memory,
 * knowledge RAG citations, connectors, and uploaded attachment snippets) for
 * real multi-turn agent chat and team collaboration.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentContextAssemblerService {

    private static final int MAX_ATTACHMENT_CONTEXT_CHARS = 12000;

    private final SkillPackageCommandService skillService;
    private final KnowledgeAndQuotaService knowledgeService;
    private final AgentMemoryCommandService memoryService;
    private final ConnectorCommandService connectorService;
    private final AgentProjectCommandService projectService;
    private final AgentAttachmentCommandService attachmentService;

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

    public record AssembledContext(
            String extraSystemContext,
            String attachmentUserPrompt,
            List<KnowledgeSearchHit> knowledgeHits,
            List<MemoryRecallHit> memoryHits,
            List<String> activeSkillCodes,
            List<String> activeConnectorNames
    ) {
        public static AssembledContext empty() {
            return new AssembledContext("", "", List.of(), List.of(), List.of(), List.of());
        }
    }

    public AssembledContext assemble(String agentCode, String taskId, String userText, TurnContextOptions options) {
        TurnContextOptions opts = options == null ? TurnContextOptions.empty() : options;
        StringBuilder sys = new StringBuilder();
        List<KnowledgeSearchHit> knowledgeHits = List.of();
        List<MemoryRecallHit> memoryHits = List.of();
        List<String> activeSkillCodes = new ArrayList<>();
        List<String> activeConnectorNames = new ArrayList<>();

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
                if (skillBuf.length() > 0) {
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

        // 5. Selected connector capabilities
        if (opts.connectorIds() != null && !opts.connectorIds().isEmpty()) {
            try {
                Set<String> idSet = new LinkedHashSet<>(opts.connectorIds());
                List<ConnectorInstanceView> matched = connectorService.listInstances().stream()
                        .filter(c -> idSet.contains(c.id()) || idSet.contains(c.kind()))
                        .toList();
                if (!matched.isEmpty()) {
                    sys.append("## 已启用外部连接器上下文\n");
                    for (ConnectorInstanceView c : matched) {
                        activeConnectorNames.add(c.name());
                        sys.append("- ").append(c.name()).append(" (`").append(c.kind()).append("`, 模式 ")
                                .append(c.mcpMode()).append(", 状态 ").append(c.enabled() != null && c.enabled() == 1 ? "启用" : "停用")
                                .append(")\n");
                    }
                    sys.append("\n");
                }
            } catch (Exception e) {
                log.debug("[mate-agent-ctx] connector assembly skipped: {}", e.getMessage());
            }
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
                activeConnectorNames
        );
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max) + "...";
    }
}
