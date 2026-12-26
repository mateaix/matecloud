package vip.mate.agent.application.command;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IAgentPluginRepository;
import vip.mate.agent.domain.model.aggregate.AgentPluginAggregate;
import vip.mate.agent.domain.service.PluginManifestDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.PluginStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AgentPluginCommandService {

    private final IAgentPluginRepository repository;
    private final PluginManifestDomainService manifestService;
    private final ObjectMapper objectMapper;

    public record InstallPluginCommand(String pluginCode, String name, String version,
                                       String author, String description, String entryPoint,
                                       List<String> permissions) {}

    public List<AgentPluginAggregate> list() {
        return repository.findVisible(AgentAuthContext.currentTenantId());
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentPluginAggregate install(InstallPluginCommand cmd) {
        manifestService.validateManifest(cmd.pluginCode(), cmd.version(), cmd.permissions());
        repository.findByCode(cmd.pluginCode()).ifPresent(p -> {
            throw new BizException(AgentErrorCode.DUPLICATE_PROFILE_CODE.getCode(),
                    "Plugin code already exists: " + cmd.pluginCode());
        });
        String permsJson;
        try {
            permsJson = objectMapper.writeValueAsString(cmd.permissions() == null ? List.of() : cmd.permissions());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize permissions", e);
        }
        AgentPluginAggregate agg = AgentPluginAggregate.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(AgentAuthContext.currentTenantId())
                .pluginCode(cmd.pluginCode())
                .name(cmd.name() == null || cmd.name().isBlank() ? cmd.pluginCode() : cmd.name().trim())
                .version(cmd.version().trim())
                .author(cmd.author() == null || cmd.author().isBlank() ? "custom" : cmd.author().trim())
                .description(cmd.description())
                .entryPoint(cmd.entryPoint())
                .permissionsJson(permsJson)
                .status(PluginStatus.INSTALLED)
                .builtin(0)
                .build();
        repository.save(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentPluginAggregate toggle(String id, boolean enabled) {
        AgentPluginAggregate agg = mustOwn(id);
        if (enabled) agg.enable(); else agg.disable();
        repository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentPluginAggregate upgrade(String id, String version) {
        manifestService.validateSemver(version);
        AgentPluginAggregate agg = mustOwn(id);
        agg.upgradeVersion(version);
        repository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public void uninstall(String id) {
        AgentPluginAggregate agg = mustOwn(id);
        if (agg.isBuiltin()) {
            throw new BizException(AgentErrorCode.CANNOT_DELETE_BUILTIN.getCode(),
                    "Cannot uninstall built-in plugin: " + agg.getPluginCode());
        }
        repository.deleteById(id);
    }

    private AgentPluginAggregate mustOwn(String id) {
        AgentPluginAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Plugin not found"));
        String tenant = AgentAuthContext.currentTenantId();
        if (!tenant.equals(agg.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }
}
