package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.types.enums.StepKind;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Pure Java self-evolution analyzer that distills succeeded task trajectories
 * into reusable skill playbooks and procedural memory entries.
 */
public class SkillDistillationDomainService {

    public record DistilledBlueprint(String proposedSkillCode, String proposedTitle,
                                     String extractedPattern, int confidence) {}

    public DistilledBlueprint distill(AgentTaskAggregate task, List<AgentStepEntity> steps) {
        if (task == null) {
            throw new BizException(AgentErrorCode.TASK_NOT_FOUND);
        }
        if (task.getStatus() != TaskStatus.SUCCEEDED) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Only SUCCEEDED tasks can be distilled into skills");
        }
        List<AgentStepEntity> ordered = (steps == null ? List.<AgentStepEntity>of() : steps).stream()
                .filter(s -> s.getKind() == StepKind.TOOL_CALL || s.getKind() == StepKind.TOOL_RESULT
                        || s.getKind() == StepKind.PLAN || s.getKind() == StepKind.MESSAGE)
                .sorted(Comparator.comparingInt(s -> s.getStepNo() == null ? 0 : s.getStepNo()))
                .toList();
        if (ordered.isEmpty()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Task has no distillable execution steps");
        }

        StringBuilder md = new StringBuilder();
        md.append("# ").append(task.getTitle()).append("\n\n");
        md.append("- Source Agent: `").append(task.getAgentCode()).append("`\n");
        md.append("- Goal: ").append(safe(task.getGoal())).append("\n\n");
        md.append("## Replayable Procedure\n");
        int toolCalls = 0;
        for (AgentStepEntity s : ordered) {
            if (s.getKind() == StepKind.TOOL_CALL) toolCalls++;
            md.append(s.getStepNo()).append(". **").append(s.getKind()).append("**");
            if (s.getToolName() != null && !s.getToolName().isBlank()) {
                md.append(" (`").append(s.getToolName()).append("`)");
            }
            md.append(": ").append(truncate(safe(s.getContentSummary()), 240)).append("\n");
        }

        String normalizedCode = buildSkillCode(task.getAgentCode(), task.getId());
        String title = "自动提炼：" + truncate(task.getTitle(), 48);
        int confidence = Math.min(95, 60 + Math.min(toolCalls * 8, 25) + Math.min(ordered.size() * 2, 10));
        return new DistilledBlueprint(normalizedCode, title, md.toString(), confidence);
    }

    private String buildSkillCode(String agentCode, String taskId) {
        String a = (agentCode == null ? "agent" : agentCode).toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        String t = (taskId == null ? "0000" : taskId).toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
        String suffix = t.length() > 8 ? t.substring(t.length() - 8) : t;
        String base = "auto-" + (a.length() > 20 ? a.substring(0, 20) : a) + "-" + suffix;
        return base.replaceAll("-+", "-");
    }

    private String safe(String s) {
        return s == null ? "" : s.replace("\r", " ").replace("\n", " ").trim();
    }

    private String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
