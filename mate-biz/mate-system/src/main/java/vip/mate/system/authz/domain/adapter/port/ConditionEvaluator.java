package vip.mate.system.authz.domain.adapter.port;

import java.time.Instant;
import java.util.Map;

/**
 * Allow-listed pure-function condition evaluator (NO arbitrary script engines — RFC-065 §5.2).
 */
public interface ConditionEvaluator {

    record ConditionResult(boolean passed, Instant validUntil) {
        public static ConditionResult pass() {
            return new ConditionResult(true, null);
        }

        public static ConditionResult passUntil(Instant validUntil) {
            return new ConditionResult(true, validUntil);
        }

        public static ConditionResult fail() {
            return new ConditionResult(false, null);
        }
    }

    boolean isSupported(String conditionName);

    ConditionResult evaluate(String conditionName,
                             Map<String, Object> tupleContext,
                             Map<String, Object> runtimeContext,
                             Instant serverNow);
}
