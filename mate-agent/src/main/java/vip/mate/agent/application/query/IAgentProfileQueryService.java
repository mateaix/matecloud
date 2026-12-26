package vip.mate.agent.application.query;

import vip.mate.agent.types.enums.AgentKind;

import java.util.List;

public interface IAgentProfileQueryService {

    record AgentProfileView(
            String id,
            String code,
            String name,
            String nameEn,
            String kind,
            String roleType,
            String description,
            String icon,
            String modelCode,
            String systemPrompt,
            String hitlPolicy,
            String riskCeiling,
            List<String> toolAllowlist,
            List<String> memberCodes,
            Integer enabled,
            Integer builtIn,
            Integer sort,
            String mbtiType,
            String shareScope,
            String forkedFromId,
            Integer forkCount
    ) {}

    List<AgentProfileView> list(AgentKind kind, Boolean enabledOnly);
    AgentProfileView detail(String id);
}
