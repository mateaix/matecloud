package vip.mate.system.authz.domain.evaluator;

import vip.mate.base.authz.ObjectRef;
import vip.mate.base.authz.SubjectRef;
import vip.mate.system.authz.domain.adapter.port.TupleQueryPort;
import vip.mate.system.authz.domain.dsl.AuthzSchema;
import vip.mate.system.authz.domain.model.CheckEvalResult;
import vip.mate.system.authz.domain.model.EvalOptions;
import vip.mate.system.authz.domain.model.ListObjectsEvalResult;
import vip.mate.system.authz.domain.model.StoredTuple;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure domain {@code ListObjects} evaluator (RFC-065 §5.5).
 *
 * <p>Uses reverse BFS from {@code subject} (plus wildcard and Leopard closure) bounded by
 * {@code maxTuplesScanned} AND {@code limit}, then verifies each candidate of {@code objectType}
 * through {@link CheckEvaluator} so {@code and} / {@code but not} exclusions are always exact.
 */
public class ListObjectsEvaluator {

    private final TupleQueryPort tupleQueryPort;
    private final CheckEvaluator checkEvaluator;

    public ListObjectsEvaluator(TupleQueryPort tupleQueryPort, CheckEvaluator checkEvaluator) {
        this.tupleQueryPort = tupleQueryPort;
        this.checkEvaluator = checkEvaluator;
    }

    public ListObjectsEvalResult listObjects(String tenantId,
                                             AuthzSchema schema,
                                             String objectType,
                                             String relation,
                                             SubjectRef subject,
                                             int requestedLimit,
                                             Map<String, Object> runtimeContext,
                                             Instant serverNow,
                                             EvalOptions options) {
        EvalOptions effective = options == null ? EvalOptions.defaults() : options;
        int limit = requestedLimit > 0 ? Math.min(requestedLimit, 1000) : 1000;
        int scanBudget = Math.max(effective.maxTuplesScanned(), 1);
        int scanned = 0;
        boolean truncated = false;

        Set<String> visitedSubjects = new LinkedHashSet<>();
        Deque<SubjectRef> queue = new ArrayDeque<>();
        enqueue(subject, queue, visitedSubjects);
        if (!subject.isWildcard() && !subject.isUserset()) {
            enqueue(SubjectRef.wildcard(subject.type()), queue, visitedSubjects);
        }
        // Seed with Leopard closure (e.g. dept:10#member, dept:1#member).
        Set<String> closure = tupleQueryPort.findSubjectClosure(tenantId, subject);
        for (String ref : closure) {
            try {
                enqueue(SubjectRef.parse(ref), queue, visitedSubjects);
            } catch (Exception ignored) {
                // ignore malformed entry
            }
        }

        Set<String> candidateObjectIds = new LinkedHashSet<>();
        while (!queue.isEmpty()) {
            int remainingBudget = scanBudget - scanned;
            if (remainingBudget <= 0) {
                truncated = true;
                break;
            }
            SubjectRef current = queue.poll();
            List<StoredTuple> edges = tupleQueryPort.findBySubject(
                    tenantId,
                    current.type(),
                    current.id(),
                    current.relation(),
                    null,
                    null,
                    remainingBudget + 1);
            if (edges.size() > remainingBudget) {
                truncated = true;
                edges = edges.subList(0, remainingBudget);
            }
            scanned += edges.size();

            for (StoredTuple edge : edges) {
                if (edge.objectType().equals(objectType)) {
                    candidateObjectIds.add(edge.objectId());
                }
                // Follow reverse edge so containers (workspace/dept/group) reach nested resources.
                SubjectRef nextObjAsDirect = SubjectRef.of(edge.objectType(), edge.objectId());
                enqueue(nextObjAsDirect, queue, visitedSubjects);
                SubjectRef nextObjAsUserset = SubjectRef.ofUserset(edge.objectType(), edge.objectId(), edge.relation());
                enqueue(nextObjAsUserset, queue, visitedSubjects);
            }
        }

        // Exact forward check verification to honor AND / BUT NOT / conditions.
        CheckEvaluator.Session session = checkEvaluator.newSession(
                tenantId, schema, runtimeContext, serverNow, effective);
        List<String> allowedIds = new ArrayList<>();
        for (String candidateId : candidateObjectIds) {
            if (allowedIds.size() >= limit) {
                truncated = true;
                break;
            }
            CheckEvalResult checkRes = session.check(ObjectRef.of(objectType, candidateId), relation, subject);
            if (checkRes.allowed()) {
                allowedIds.add(candidateId);
            }
        }
        return new ListObjectsEvalResult(allowedIds, truncated, scanned);
    }

    private static void enqueue(SubjectRef ref, Deque<SubjectRef> queue, Set<String> visited) {
        if (visited.add(ref.format())) {
            queue.add(ref);
        }
    }
}
