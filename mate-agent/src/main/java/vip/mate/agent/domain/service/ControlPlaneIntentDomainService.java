package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.valobj.ControlPlaneIntent;
import vip.mate.agent.types.enums.ToolRiskLevel;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pure Java deterministic CN/EN intent parser for the Conversational Control Plane.
 * Read actions are classified L0 (immediate); mutating actions are L1+ (require confirmation).
 */
public class ControlPlaneIntentDomainService {

    public ControlPlaneIntent parse(String utterance) {
        String raw = utterance == null ? "" : utterance.trim();
        String lower = raw.toLowerCase(Locale.ROOT);
        Map<String, String> params = new LinkedHashMap<>();

        if (containsAny(lower, "列出专家", "查看专家", "list expert", "show expert")) {
            return new ControlPlaneIntent("LIST_EXPERTS", ToolRiskLevel.L0, params, "查询当前租户可见的智能体专家与团队列表");
        }
        if (containsAny(lower, "列出技能", "查看技能", "list skill", "show skill")) {
            return new ControlPlaneIntent("LIST_SKILLS", ToolRiskLevel.L0, params, "查询共享技能包列表");
        }
        if (containsAny(lower, "列出连接器", "查看连接器", "list connector", "show connector")) {
            return new ControlPlaneIntent("LIST_CONNECTORS", ToolRiskLevel.L0, params, "查询已注册的连接器实例列表");
        }
        if (containsAny(lower, "创建定时任务", "新建定时任务", "create schedule")) {
            params.put("name", extractAfter(raw, "任务", "schedule", "每日自动巡检"));
            params.put("agentCode", "ops-sre");
            params.put("cronExpression", "0 9 * * *");
            params.put("prompt", raw);
            return new ControlPlaneIntent("CREATE_SCHEDULE", ToolRiskLevel.L1, params,
                    "创建定时巡检任务（L1 变更操作，需二次确认）");
        }
        if (containsAny(lower, "新增知识库", "创建知识", "add knowledge", "create knowledge")) {
            params.put("title", extractAfter(raw, "知识库", "knowledge", "对话沉淀知识"));
            params.put("category", "runbook");
            params.put("content", raw);
            return new ControlPlaneIntent("CREATE_KNOWLEDGE", ToolRiskLevel.L1, params,
                    "新增 RAG 知识库文档（L1 变更操作，需二次确认）");
        }
        return new ControlPlaneIntent("UNKNOWN", ToolRiskLevel.L0, params,
                "未匹配到已知控制面元指令（支持：列出专家 / 列出技能 / 列出连接器 / 创建定时任务 / 新增知识库）");
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }

    private String extractAfter(String raw, String zhKey, String enKey, String fallback) {
        int idx = raw.indexOf(zhKey);
        if (idx >= 0 && idx + zhKey.length() < raw.length()) {
            String tail = raw.substring(idx + zhKey.length()).trim();
            if (!tail.isBlank()) return tail.length() > 40 ? tail.substring(0, 40) : tail;
        }
        int eidx = raw.toLowerCase(Locale.ROOT).indexOf(enKey);
        if (eidx >= 0 && eidx + enKey.length() < raw.length()) {
            String tail = raw.substring(eidx + enKey.length()).trim();
            if (!tail.isBlank()) return tail.length() > 40 ? tail.substring(0, 40) : tail;
        }
        return fallback;
    }
}
