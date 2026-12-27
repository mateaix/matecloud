package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.LlmProtocol;
import vip.mate.agent.types.enums.LlmPurpose;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LlmProviderAggregate {
    private String id;
    private String tenantId;
    private String providerCode;
    private String displayName;
    private LlmProtocol protocol;
    private LlmPurpose purpose;
    private String baseUrl;
    private String encryptedApiKey;
    private String modelsJson;
    private String defaultModel;
    private Integer isActive;
    private Integer enabled;
    private String lastTestStatus;
    private String lastTestMessage;
    private Long lastTestLatencyMs;
    private Integer priority;
    private Integer failoverEnabled;
    private Integer streamUsage;
    private String note;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static LlmProviderAggregate create(String id, String tenantId, String providerCode,
                                              String displayName, LlmProtocol protocol, LlmPurpose purpose,
                                              String baseUrl, String encryptedApiKey, String modelsJson,
                                              String defaultModel, String note) {
        if (providerCode == null || !providerCode.matches("^[a-z0-9][a-z0-9_-]{1,62}$")) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "providerCode must match ^[a-z0-9][a-z0-9_-]{1,62}$");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "displayName is required");
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "baseUrl is required");
        }
        return LlmProviderAggregate.builder()
                .id(id)
                .tenantId(tenantId == null || tenantId.isBlank() ? "0" : tenantId)
                .providerCode(providerCode.trim())
                .displayName(displayName.trim())
                .protocol(protocol == null ? LlmProtocol.OPENAI_COMPAT : protocol)
                .purpose(purpose == null ? LlmPurpose.CHAT : purpose)
                .baseUrl(baseUrl.trim())
                .encryptedApiKey(encryptedApiKey == null ? "" : encryptedApiKey)
                .modelsJson(modelsJson == null || modelsJson.isBlank() ? "[]" : modelsJson)
                .defaultModel(defaultModel == null ? "" : defaultModel.trim())
                .isActive(0)
                .enabled(1)
                .lastTestStatus("UNTESTED")
                .lastTestMessage("")
                .lastTestLatencyMs(0L)
                .priority(100)
                .failoverEnabled(1)
                .streamUsage(1)
                .note(note == null ? "" : note.trim())
                .build();
    }

    public boolean hasApiKey() {
        return encryptedApiKey != null && !encryptedApiKey.isBlank();
    }

    public boolean isEnabled() {
        return Integer.valueOf(1).equals(this.enabled);
    }

    public boolean isActiveDefault() {
        return Integer.valueOf(1).equals(this.isActive);
    }

    public boolean isFailoverEnabled() {
        return this.failoverEnabled == null || Integer.valueOf(1).equals(this.failoverEnabled);
    }

    public boolean isStreamUsageEnabled() {
        return this.streamUsage == null || Integer.valueOf(1).equals(this.streamUsage);
    }

    public int effectivePriority() {
        return this.priority == null ? 100 : this.priority;
    }

    public void toggleEnabled(boolean enable) {
        this.enabled = enable ? 1 : 0;
        if (!enable) {
            this.isActive = 0;
        }
    }

    public void markActive(String model) {
        if (!isEnabled()) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Cannot activate a disabled LLM provider");
        }
        this.isActive = 1;
        if (model != null && !model.isBlank()) {
            this.defaultModel = model.trim();
        }
    }

    public void recordTest(boolean ok, String message, long latencyMs) {
        this.lastTestStatus = ok ? "OK" : "FAILED";
        String msg = message == null ? "" : message;
        this.lastTestMessage = msg.length() > 480 ? msg.substring(0, 480) : msg;
        this.lastTestLatencyMs = Math.max(0L, latencyMs);
    }
}
