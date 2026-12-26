package vip.mate.agent.application.command;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IConsoleThemeRepository;
import vip.mate.agent.domain.model.aggregate.ConsoleThemeAggregate;
import vip.mate.agent.domain.service.ThemeManifestDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.ThemeMode;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ConsoleThemeCommandService {

    private final IConsoleThemeRepository repository;
    private final ThemeManifestDomainService validator;
    private final ObjectMapper objectMapper;

    public record CreateThemeCommand(String themeCode, String name, ThemeMode mode, Map<String, String> tokens) {}

    public List<ConsoleThemeAggregate> list() {
        return repository.findVisible(AgentAuthContext.currentTenantId());
    }

    public ConsoleThemeAggregate getActive() {
        return list().stream().filter(ConsoleThemeAggregate::isActive).findFirst()
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                        "No active theme configured (no silent fallback)"));
    }

    @Transactional(rollbackFor = Exception.class)
    public ConsoleThemeAggregate create(CreateThemeCommand cmd) {
        validator.validateTokens(cmd.tokens());
        if (cmd.themeCode() == null || !cmd.themeCode().matches("^[a-z0-9][a-z0-9_-]{1,62}$")) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Invalid themeCode");
        }
        repository.findByCode(cmd.themeCode()).ifPresent(t -> {
            throw new BizException(AgentErrorCode.DUPLICATE_PROFILE_CODE.getCode(), "Theme code already exists");
        });
        String json;
        try {
            json = objectMapper.writeValueAsString(cmd.tokens());
        } catch (Exception e) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Corrupt theme tokens JSON");
        }
        ConsoleThemeAggregate agg = ConsoleThemeAggregate.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(AgentAuthContext.currentTenantId())
                .themeCode(cmd.themeCode())
                .name(cmd.name() == null || cmd.name().isBlank() ? cmd.themeCode() : cmd.name().trim())
                .mode(cmd.mode() == null ? ThemeMode.LIGHT : cmd.mode())
                .tokensJson(json)
                .active(0)
                .builtin(0)
                .build();
        repository.save(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public ConsoleThemeAggregate activate(String id) {
        ConsoleThemeAggregate target = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Theme not found"));
        String tenant = AgentAuthContext.currentTenantId();
        if (!tenant.equals(target.getTenantId()) && !"0".equals(target.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        // Strict validation before switching — NO silent fallback
        try {
            Map<String, String> parsed = objectMapper.readValue(target.getTokensJson(), new TypeReference<>() {});
            validator.validateTokens(parsed);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception e) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Theme tokens JSON is corrupted; refusing to activate");
        }
        for (ConsoleThemeAggregate t : repository.findVisible(tenant)) {
            if (tenant.equals(t.getTenantId()) && t.isActive() && !t.getId().equals(target.getId())) {
                t.setActive(0);
                repository.update(t);
            }
        }
        if (tenant.equals(target.getTenantId())) {
            target.setActive(1);
            repository.update(target);
            return target;
        }
        // Non-system tenant activating a global seed theme: upsert a tenant-scoped copy
        String tenantCode = target.getThemeCode() + "-" + tenant;
        ConsoleThemeAggregate existing = repository.findByCode(tenantCode).orElse(null);
        if (existing != null && tenant.equals(existing.getTenantId())) {
            existing.setTokensJson(target.getTokensJson());
            existing.setActive(1);
            repository.update(existing);
            return existing;
        }
        ConsoleThemeAggregate clone = ConsoleThemeAggregate.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(tenant)
                .themeCode(tenantCode)
                .name(target.getName())
                .mode(target.getMode())
                .tokensJson(target.getTokensJson())
                .active(1)
                .builtin(0)
                .build();
        repository.save(clone);
        return clone;
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        ConsoleThemeAggregate target = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Theme not found"));
        if (!AgentAuthContext.currentTenantId().equals(target.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        if (target.isBuiltin() || target.isActive()) {
            throw new BizException(AgentErrorCode.CANNOT_DELETE_BUILTIN.getCode(),
                    "Cannot delete built-in or active theme");
        }
        repository.deleteById(id);
    }
}
