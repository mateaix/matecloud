package vip.mate.system.authz.domain.evaluator;

import vip.mate.base.authz.ObjectRef;
import vip.mate.base.authz.SubjectRef;
import vip.mate.system.authz.domain.dsl.AuthzSchema;
import vip.mate.system.authz.domain.model.CheckEvalResult;
import vip.mate.system.authz.domain.model.EvalOptions;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluates a batch of Check queries while sharing request-scoped memoization.
 */
public class BatchCheckEvaluator {

    public record BatchItem(String key, ObjectRef object, String relation, SubjectRef subject) {
    }

    private final CheckEvaluator checkEvaluator;

    public BatchCheckEvaluator(CheckEvaluator checkEvaluator) {
        this.checkEvaluator = checkEvaluator;
    }

    public Map<String, Boolean> evaluate(String tenantId,
                                         AuthzSchema schema,
                                         List<BatchItem> items,
                                         Map<String, Object> runtimeContext,
                                         Instant serverNow,
                                         EvalOptions options) {
        Map<String, Boolean> results = new LinkedHashMap<>();
        if (items == null || items.isEmpty()) {
            return results;
        }
        CheckEvaluator.Session session = checkEvaluator.newSession(tenantId, schema, runtimeContext, serverNow, options);
        for (BatchItem item : items) {
            CheckEvalResult res = session.check(item.object(), item.relation(), item.subject());
            results.put(item.key(), res.allowed());
        }
        return results;
    }
}
