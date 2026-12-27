package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.valobj.LlmFailureKind;
import vip.mate.agent.domain.model.valobj.LlmHealthEntry;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-process circuit-breaker and health registry for LLM providers and models.
 * Provider-scoped failures (AUTH, INSUFFICIENT_BALANCE, RATE_LIMIT) cool down
 * the entire provider; model-scoped failures (MODEL_NOT_FOUND, TIMEOUT, UNAVAILABLE)
 * cool down only the affected model. BAD_REQUEST never trips the circuit.
 */
public class LlmHealthRegistry {

    private static final long[] COOLDOWN_LADDER_SEC = {60L, 180L, 450L, 900L};

    private final Clock clock;
    private final Map<String, CircuitState> states = new ConcurrentHashMap<>();

    public LlmHealthRegistry() {
        this(Clock.systemUTC());
    }

    public LlmHealthRegistry(Clock clock) {
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    private static final class CircuitState {
        final String providerCode;
        final String modelId;
        final String scope;
        LlmFailureKind failureKind;
        int consecutiveFailures;
        String lastError = "";
        long cooldownUntilEpochMs;
        long lastSuccessEpochMs;
        long lastFailureEpochMs;

        CircuitState(String providerCode, String modelId, String scope) {
            this.providerCode = providerCode;
            this.modelId = modelId;
            this.scope = scope;
        }
    }

    public LlmFailureKind classifyError(int httpStatus, String errorMessage) {
        String msg = errorMessage == null ? "" : errorMessage.toLowerCase(Locale.ROOT);
        if (httpStatus == 401 || httpStatus == 403
                || msg.contains("invalid_api_key") || msg.contains("invalid api key")
                || msg.contains("unauthorized") || msg.contains("authentication failed")) {
            return LlmFailureKind.AUTH;
        }
        if (httpStatus == 402
                || msg.contains("insufficient_quota") || msg.contains("insufficient balance")
                || msg.contains("insufficient_balance") || msg.contains("arrears")
                || msg.contains("quota exceeded")) {
            return LlmFailureKind.INSUFFICIENT_BALANCE;
        }
        if (httpStatus == 429
                || msg.contains("rate_limit") || msg.contains("rate limit")
                || msg.contains("too many requests")) {
            return LlmFailureKind.RATE_LIMIT;
        }
        if (httpStatus == 404
                || msg.contains("model_not_found") || msg.contains("does not exist")
                || msg.contains("unknown model")) {
            return LlmFailureKind.MODEL_NOT_FOUND;
        }
        if (httpStatus == 408 || httpStatus == 504
                || msg.contains("timed out") || msg.contains("timeout")) {
            return LlmFailureKind.TIMEOUT;
        }
        if (httpStatus == 500 || httpStatus == 502 || httpStatus == 503
                || msg.contains("connection refused") || msg.contains("connect exception")
                || msg.contains("connectexception") || msg.contains("service unavailable")
                || msg.contains("bad gateway")) {
            return LlmFailureKind.UNAVAILABLE;
        }
        if (httpStatus == 400 || httpStatus == 422) {
            return LlmFailureKind.BAD_REQUEST;
        }
        return LlmFailureKind.UNKNOWN;
    }

    public boolean isProviderScoped(LlmFailureKind kind) {
        return kind == LlmFailureKind.AUTH
                || kind == LlmFailureKind.INSUFFICIENT_BALANCE
                || kind == LlmFailureKind.RATE_LIMIT;
    }

    public boolean shouldFailover(LlmFailureKind kind) {
        return kind != LlmFailureKind.BAD_REQUEST;
    }

    public boolean isAvailable(String providerCode, String modelId) {
        return cooldownRemainingSec(providerCode, modelId) <= 0;
    }

    public long cooldownRemainingSec(String providerCode, String modelId) {
        long now = clock.millis();
        long providerRem = remainingForKey(providerKey(providerCode), now);
        long modelRem = (modelId == null || modelId.isBlank()) ? 0L : remainingForKey(modelKey(providerCode, modelId), now);
        return Math.max(providerRem, modelRem);
    }

    public void recordSuccess(String providerCode, String modelId) {
        long now = clock.millis();
        if (providerCode == null || providerCode.isBlank()) {
            return;
        }
        resetState(providerKey(providerCode), now);
        if (modelId != null && !modelId.isBlank()) {
            resetState(modelKey(providerCode, modelId), now);
        }
    }

    public LlmFailureKind recordFailure(String providerCode, String modelId, int httpStatus, String errorMessage) {
        LlmFailureKind kind = classifyError(httpStatus, errorMessage);
        if (kind == LlmFailureKind.BAD_REQUEST || providerCode == null || providerCode.isBlank()) {
            return kind;
        }
        boolean providerScoped = isProviderScoped(kind);
        String key = providerScoped || modelId == null || modelId.isBlank()
                ? providerKey(providerCode)
                : modelKey(providerCode, modelId);
        String scope = providerScoped || modelId == null || modelId.isBlank() ? "PROVIDER" : "MODEL";
        String storedModel = "PROVIDER".equals(scope) ? "" : modelId.trim();
        long now = clock.millis();

        states.compute(key, (k, prev) -> {
            CircuitState st = prev == null ? new CircuitState(providerCode.trim(), storedModel, scope) : prev;
            synchronized (st) {
                st.failureKind = kind;
                st.consecutiveFailures += 1;
                st.lastError = truncate(errorMessage, 320);
                st.lastFailureEpochMs = now;
                int idx = Math.min(st.consecutiveFailures - 1, COOLDOWN_LADDER_SEC.length - 1);
                st.cooldownUntilEpochMs = now + COOLDOWN_LADDER_SEC[idx] * 1000L;
            }
            return st;
        });
        return kind;
    }

    public List<LlmHealthEntry> snapshot() {
        long now = clock.millis();
        List<LlmHealthEntry> out = new ArrayList<>();
        for (CircuitState st : states.values()) {
            synchronized (st) {
                long remSec = Math.max(0L, (st.cooldownUntilEpochMs - now + 999L) / 1000L);
                String status = remSec > 0 ? "COOLDOWN" : "HEALTHY";
                out.add(new LlmHealthEntry(
                        st.providerCode,
                        st.modelId,
                        st.scope,
                        status,
                        st.failureKind == null ? "" : st.failureKind.name(),
                        st.consecutiveFailures,
                        st.lastError,
                        remSec,
                        st.lastSuccessEpochMs,
                        st.lastFailureEpochMs
                ));
            }
        }
        out.sort(Comparator.comparing(LlmHealthEntry::cooldownRemainingSec).reversed()
                .thenComparing(LlmHealthEntry::providerCode)
                .thenComparing(LlmHealthEntry::modelId));
        return out;
    }

    public void reset(String providerCode, String modelId) {
        if (providerCode == null || providerCode.isBlank()) {
            return;
        }
        if (modelId == null || modelId.isBlank()) {
            states.remove(providerKey(providerCode));
            String prefix = providerCode.trim().toLowerCase(Locale.ROOT) + "::";
            states.keySet().removeIf(k -> k.startsWith(prefix));
        } else {
            states.remove(modelKey(providerCode, modelId));
        }
    }

    public void resetAll() {
        states.clear();
    }

    private long remainingForKey(String key, long now) {
        CircuitState st = states.get(key);
        if (st == null) {
            return 0L;
        }
        synchronized (st) {
            return Math.max(0L, (st.cooldownUntilEpochMs - now + 999L) / 1000L);
        }
    }

    private void resetState(String key, long now) {
        CircuitState st = states.get(key);
        if (st == null) {
            return;
        }
        synchronized (st) {
            st.consecutiveFailures = 0;
            st.cooldownUntilEpochMs = 0L;
            st.lastError = "";
            st.failureKind = null;
            st.lastSuccessEpochMs = now;
        }
    }

    private String providerKey(String providerCode) {
        return providerCode.trim().toLowerCase(Locale.ROOT);
    }

    private String modelKey(String providerCode, String modelId) {
        return providerCode.trim().toLowerCase(Locale.ROOT) + "::" + modelId.trim().toLowerCase(Locale.ROOT);
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
