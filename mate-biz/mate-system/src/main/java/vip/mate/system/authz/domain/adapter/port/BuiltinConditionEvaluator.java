package vip.mate.system.authz.domain.adapter.port;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

/**
 * Built-in safe condition evaluator.
 * <p>Supported conditions:
 * <ul>
 *   <li>{@code not_expired}: compares {@code tupleContext.get("expires_at")} (ISO-8601 string or
 *       epoch millis) against the server-injected {@code serverNow} (never trusts client clock).</li>
 * </ul>
 */
public class BuiltinConditionEvaluator implements ConditionEvaluator {

    public static final String NOT_EXPIRED = "not_expired";
    private static final Set<String> SUPPORTED = Set.of(NOT_EXPIRED);

    @Override
    public boolean isSupported(String conditionName) {
        return conditionName != null && SUPPORTED.contains(conditionName);
    }

    @Override
    public ConditionResult evaluate(String conditionName,
                                    Map<String, Object> tupleContext,
                                    Map<String, Object> runtimeContext,
                                    Instant serverNow) {
        if (conditionName == null || conditionName.isBlank()) {
            return ConditionResult.pass();
        }
        if (NOT_EXPIRED.equals(conditionName)) {
            Instant expiresAt = parseInstant(tupleContext == null ? null : tupleContext.get("expires_at"));
            if (expiresAt == null) {
                // Fail-closed: condition requires a valid expires_at attribute.
                return ConditionResult.fail();
            }
            Instant now = serverNow == null ? Instant.now() : serverNow;
            if (now.isBefore(expiresAt)) {
                return ConditionResult.passUntil(expiresAt);
            }
            return ConditionResult.fail();
        }
        // Fail-closed for any unknown condition.
        return ConditionResult.fail();
    }

    private static Instant parseInstant(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Instant instant) {
            return instant;
        }
        if (raw instanceof Number num) {
            return Instant.ofEpochMilli(num.longValue());
        }
        String text = raw.toString().trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Instant.parse(text);
        } catch (Exception ignored) {
            try {
                return Instant.ofEpochMilli(Long.parseLong(text));
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }
}
