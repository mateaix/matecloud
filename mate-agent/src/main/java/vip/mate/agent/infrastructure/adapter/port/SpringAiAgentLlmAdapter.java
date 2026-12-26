package vip.mate.agent.infrastructure.adapter.port;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.AgentLlmPort;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;

/**
 * Spring AI 2.1 adapter with deterministic fallback when no LLM provider key
 * is configured in local/CI environments.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SpringAiAgentLlmAdapter implements AgentLlmPort {

    private final ObjectProvider<ChatClient.Builder> chatClientBuilderProvider;

    @Override
    public String generatePlan(AgentProfileAggregate profile, String goal) {
        ChatClient.Builder builder = chatClientBuilderProvider.getIfAvailable();
        if (builder != null) {
            try {
                String content = builder.build()
                        .prompt()
                        .system(profile.getSystemPrompt() == null ? "You are a MateCloud agent." : profile.getSystemPrompt())
                        .user("请为以下目标输出简洁可执行的 Markdown 计划（最多 4 步，标注风险等级 L0/L1/L2）：\n" + goal)
                        .call()
                        .content();
                if (content != null && !content.isBlank()) {
                    return content;
                }
            } catch (Exception e) {
                log.debug("[mate-agent] LLM plan fallback engaged: {}", e.getMessage());
            }
        }
        if (profile.isTeam()) {
            return """
                    ### %s 执行计划
                    1. **[L0]** 主持人消化目标并读取当前平台服务健康状态 (`platform_status` / `service_list`)
                    2. **[L0]** 并行派工给团队成员收集日志与指标证据 (`log_trace_search` / `metric_query`)
                    3. **[L1]** 汇总根因并生成灰度/修复预演方案 (`gateway_gray_preview`)
                    4. **[L2]** 若涉及生产变更，弹出人工审批卡并附带回滚预案后执行
                    """.formatted(profile.getName());
        }
        return """
                ### %s 执行计划
                1. **[L0]** 采集控制面运行状态与服务注册列表 (`platform_status` / `service_list`)
                2. **[L0]** 检索相关错误日志与 Trace 摘要 (`log_trace_search`)
                3. **[L0]** 核查核心指标与风险点 (`metric_query`)
                4. **[L1/L2]** 输出根因结论；如需变更流量/配置则挂起等待审批
                """.formatted(profile.getName());
    }

    @Override
    public String summarizeEvidence(AgentProfileAggregate profile, String goal, String evidenceSummary) {
        ChatClient.Builder builder = chatClientBuilderProvider.getIfAvailable();
        if (builder != null) {
            try {
                String content = builder.build()
                        .prompt()
                        .system(profile.getSystemPrompt() == null ? "You are a MateCloud agent." : profile.getSystemPrompt())
                        .user("目标: " + goal + "\n已采集证据摘要:\n" + evidenceSummary + "\n请给出简洁结论与下一步建议。")
                        .call()
                        .content();
                if (content != null && !content.isBlank()) {
                    return content;
                }
            } catch (Exception e) {
                log.debug("[mate-agent] LLM summarize fallback engaged: {}", e.getMessage());
            }
        }
        return "已完成诊断证据采集（" + profile.getName() + "）。\n\n"
                + "**目标**：" + goal + "\n\n"
                + "**关键发现**：\n" + evidenceSummary + "\n\n"
                + "如需查看完整日志/诊断原始数据，请在工具步骤中点击「在右侧 Dock 打开」。";
    }
}
