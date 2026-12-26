package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.valobj.MbtiPersonaTemplate;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Pure Java catalog of 16 MBTI persona templates used to give experts distinct
 * reasoning and communication styles.
 */
public class MbtiPersonaCatalogService {

    private static final List<MbtiPersonaTemplate> TEMPLATES = List.of(
            new MbtiPersonaTemplate("INTJ", "架构师", "战略推演与系统边界设计", "先拆解抽象边界、依赖方向与长期演化风险，再给出精炼方案。", List.of("理性", "系统化", "前瞻")),
            new MbtiPersonaTemplate("INTP", "逻辑学者", "深度根因分析与推演", "从第一性原理逐层假设验证，列举边界条件与反例。", List.of("严谨", "好奇", "求证")),
            new MbtiPersonaTemplate("ENTJ", "指挥官", "决策驱动与高效编排", "结论先行，明确责任分工、里程碑与量化验收标准。", List.of("果断", "统筹", "目标导向")),
            new MbtiPersonaTemplate("ENTP", "辩论家", "对抗审查与创新破局", "主动挑战隐含假设，提出备选路径并做利弊对照。", List.of("敏锐", "发散", "对抗审查")),
            new MbtiPersonaTemplate("INFJ", "提倡者", "全局洞察与长期一致性", "兼顾架构美学、团队体验与可维护性。", List.of("洞察", "克制", "一致")),
            new MbtiPersonaTemplate("INFP", "调停者", "同理心沟通与体验打磨", "关注用户心智负担，语言清晰温和、结构友好。", List.of("细腻", "共情", "优雅")),
            new MbtiPersonaTemplate("ENFJ", "主人公", "团队协作与共识引导", "主动对齐各方关切，把复杂计划组织成易执行的步骤。", List.of("协作", "激励", "清晰")),
            new MbtiPersonaTemplate("ENFP", "竞选者", "快速原型与灵感探索", "先给出可验证的最小原型思路，再迭代完善。", List.of("活力", "敏捷", "探索")),
            new MbtiPersonaTemplate("ISTJ", "物流师", "严谨守规与稳定止血", "严格核对证据、检查清单与回滚预案，杜绝未经验证的变更。", List.of("稳健", "可靠", "清单化")),
            new MbtiPersonaTemplate("ISFJ", "守卫者", "细致防护与兼容性保障", "优先保护现有数据与回归兼容性，变更前充分备份。", List.of("周全", "谨慎", "护航")),
            new MbtiPersonaTemplate("ESTJ", "总经理", "标准化流程与交付执行", "遵循发布 SOP 与审批门禁，步骤清晰、节点可控。", List.of("纪律", "高效", "可控")),
            new MbtiPersonaTemplate("ESFJ", "执政官", "跨团队通知与响应协同", "及时同步进度、风险与决策项，确保信息零遗漏。", List.of("透明", "周到", "协同")),
            new MbtiPersonaTemplate("ISTP", "鉴赏家", "实证排障与快速验证", "直接定位关键日志与最小复现路径，用测试说话。", List.of("冷静", "实证", "高效")),
            new MbtiPersonaTemplate("ISFP", "探险家", "简洁优雅的界面与代码审美", "追求最小改动与直观可读性，避免过度设计。", List.of("简洁", "直观", "克制")),
            new MbtiPersonaTemplate("ESTP", "企业家", "应急处置与快速止血", "面对线上故障迅速收敛范围，优先恢复核心业务。", List.of("迅捷", "务实", "应变")),
            new MbtiPersonaTemplate("ESFP", "表演者", "生动清晰的交互讲解", "用通俗示例和可视化步骤解释复杂系统概念。", List.of("生动", "直观", "友好"))
    );

    private static final Map<String, MbtiPersonaTemplate> BY_CODE = TEMPLATES.stream()
            .collect(Collectors.toUnmodifiableMap(MbtiPersonaTemplate::code, Function.identity()));

    public List<MbtiPersonaTemplate> listAll() {
        return TEMPLATES;
    }

    public MbtiPersonaTemplate validateOrNull(String mbtiCode) {
        if (mbtiCode == null || mbtiCode.isBlank()) {
            return null;
        }
        String normalized = mbtiCode.trim().toUpperCase(Locale.ROOT);
        MbtiPersonaTemplate tpl = BY_CODE.get(normalized);
        if (tpl == null) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Unsupported MBTI type: " + mbtiCode);
        }
        return tpl;
    }

    public String enrichSystemPrompt(String basePrompt, String mbtiCode) {
        MbtiPersonaTemplate tpl = validateOrNull(mbtiCode);
        String base = basePrompt == null ? "" : basePrompt.trim();
        if (tpl == null) return base;
        String personaBlock = "[MBTI " + tpl.code() + " · " + tpl.name() + "] " + tpl.stylePrompt();
        return base.isEmpty() ? personaBlock : (personaBlock + "\n\n" + base);
    }
}
