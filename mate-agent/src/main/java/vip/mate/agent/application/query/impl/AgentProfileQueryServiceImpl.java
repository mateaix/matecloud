package vip.mate.agent.application.query.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import vip.mate.agent.application.query.IAgentProfileQueryService;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.AgentKind;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AgentProfileQueryServiceImpl implements IAgentProfileQueryService {

    private final IAgentProfileRepository repository;
    private final ObjectMapper objectMapper;

    @Override
    public List<AgentProfileView> list(AgentKind kind, Boolean enabledOnly) {
        return repository.findVisible(AgentAuthContext.currentTenantId(), kind, enabledOnly)
                .stream().map(this::toView).toList();
    }

    @Override
    public AgentProfileView detail(String id) {
        AgentProfileAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        String tenantId = AgentAuthContext.currentTenantId();
        if (agg.getTenantId() != null && !"0".equals(agg.getTenantId()) && !agg.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.PROFILE_NOT_FOUND);
        }
        return toView(agg);
    }

    private AgentProfileView toView(AgentProfileAggregate a) {
        return new AgentProfileView(
                a.getId(), a.getCode(), a.getName(), a.getNameEn(),
                a.getKind() == null ? null : a.getKind().name(),
                a.getRoleType() == null ? null : a.getRoleType().name(),
                a.getDescription(), a.getIcon(), a.getModelCode(), a.getSystemPrompt(),
                a.getHitlPolicy() == null ? null : a.getHitlPolicy().name(),
                a.getRiskCeiling() == null ? null : a.getRiskCeiling().name(),
                readList(a.getToolAllowlistJson()),
                readList(a.getMemberIdsJson()),
                a.getEnabled(), a.getBuiltIn(), a.getSort(),
                a.getMbtiType(),
                a.getShareScope() == null ? "TENANT" : a.getShareScope().name(),
                a.getForkedFromId(),
                a.getForkCount() == null ? 0 : a.getForkCount()
        );
    }

    private List<String> readList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
