package vip.mate.system.authz.domain.evaluator;

import org.junit.jupiter.api.Test;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.authz.ObjectRef;
import vip.mate.base.authz.SubjectRef;
import vip.mate.base.exception.BizException;
import vip.mate.system.authz.domain.adapter.port.BuiltinConditionEvaluator;
import vip.mate.system.authz.domain.adapter.port.TupleQueryPort;
import vip.mate.system.authz.domain.dsl.AuthzSchema;
import vip.mate.system.authz.domain.dsl.DslParser;
import vip.mate.system.authz.domain.model.CheckEvalResult;
import vip.mate.system.authz.domain.model.EvalOptions;
import vip.mate.system.authz.domain.model.StoredTuple;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CheckEvaluatorTest {

    static class InMemoryTupleStore implements TupleQueryPort {
        final List<StoredTuple> tuples = new ArrayList<>();
        Set<String> forcedClosure = Collections.emptySet();

        void add(String objType, String objId, String rel, String subType, String subId, String subRel) {
            tuples.add(new StoredTuple(objType, objId, rel, subType, subId, subRel, null, Map.of(), 1L));
        }

        void addWithCond(String objType, String objId, String rel, String subType, String subId, String subRel,
                         String cond, Map<String, Object> ctx) {
            tuples.add(new StoredTuple(objType, objId, rel, subType, subId, subRel, cond, ctx, 1L));
        }

        @Override
        public Optional<StoredTuple> findDirectTuple(String tenantId, String ot, String oid, String rel,
                                                     String st, String sid, String sr) {
            return tuples.stream().filter(t -> t.objectType().equals(ot) && t.objectId().equals(oid)
                    && t.relation().equals(rel) && t.subjectType().equals(st)
                    && t.subjectId().equals(sid) && t.subjectRelation().equals(sr)).findFirst();
        }

        @Override
        public List<StoredTuple> findByObjectAndRelation(String tenantId, String ot, String oid, String rel) {
            return tuples.stream().filter(t -> t.objectType().equals(ot) && t.objectId().equals(oid)
                    && t.relation().equals(rel)).toList();
        }

        @Override
        public List<StoredTuple> findByObjectsAndRelation(String tenantId, String ot, Collection<String> oids, String rel) {
            return tuples.stream().filter(t -> t.objectType().equals(ot) && oids.contains(t.objectId())
                    && t.relation().equals(rel)).toList();
        }

        @Override
        public List<StoredTuple> findBySubject(String tenantId, String st, String sid, String sr,
                                               String otFilter, String relFilter, int limit) {
            return tuples.stream().filter(t -> t.subjectType().equals(st) && t.subjectId().equals(sid)
                    && t.subjectRelation().equals(sr)
                    && (otFilter == null || t.objectType().equals(otFilter))
                    && (relFilter == null || t.relation().equals(relFilter))).limit(limit).toList();
        }

        @Override
        public Set<String> findSubjectClosure(String tenantId, SubjectRef subject) {
            return forcedClosure;
        }

        @Override
        public boolean existsByObjectType(String tenantId, String objectType) {
            return tuples.stream().anyMatch(t -> t.objectType().equals(objectType));
        }

        @Override
        public boolean existsByObjectTypeAndRelation(String tenantId, String objectType, String relation) {
            return tuples.stream().anyMatch(t -> t.objectType().equals(objectType) && t.relation().equals(relation));
        }
    }

    private final DslParser parser = new DslParser();

    @Test
    void supportsHierarchyUsersetTtuAndExclusion() {
        AuthzSchema schema = parser.parse("""
                schema 1.0
                type user
                type agent
                type dept
                  relations
                    define parent: [dept]
                    define member: [user] or member from parent
                type workspace
                  relations
                    define member: [user, dept#member]
                type project
                  relations
                    define workspace: [workspace]
                    define owner: [user]
                    define viewer: [user, agent, dept#member] or owner or member from workspace
                    define blocked: [user]
                    define can_read: viewer but not blocked
                """);
        InMemoryTupleStore store = new InMemoryTupleStore();
        store.add("dept", "root", "member", "user", "alice", "");
        store.add("dept", "child", "parent", "dept", "root", "");
        store.add("workspace", "ws1", "member", "dept", "child", "member");
        store.add("project", "p1", "workspace", "workspace", "ws1", "");
        store.add("project", "p1", "viewer", "agent", "codex", "");
        // Bob is blocked explicitly despite workspace access.
        store.add("workspace", "ws1", "member", "user", "bob", "");
        store.add("project", "p1", "blocked", "user", "bob", "");

        CheckEvaluator evaluator = new CheckEvaluator(store, new BuiltinConditionEvaluator());
        Instant now = Instant.parse("2027-01-01T00:00:00Z");

        assertThat(evaluator.evaluate("t1", schema, ObjectRef.of("project", "p1"), "can_read",
                SubjectRef.of("user", "alice"), Map.of(), now, EvalOptions.defaults().withDebugTrace(true)).allowed()).isTrue();
        assertThat(evaluator.evaluate("t1", schema, ObjectRef.of("project", "p1"), "can_read",
                SubjectRef.of("agent", "codex"), Map.of(), now, EvalOptions.defaults()).allowed()).isTrue();
        assertThat(evaluator.evaluate("t1", schema, ObjectRef.of("project", "p1"), "can_read",
                SubjectRef.of("user", "bob"), Map.of(), now, EvalOptions.defaults()).allowed()).isFalse();
    }

    @Test
    void enforcesNotExpiredConditionAndPropagatesValidUntil() {
        AuthzSchema schema = parser.parse("""
                schema 1.0
                type user
                type connector
                  relations
                    define shared_with: [user:* with not_expired]
                    define can_use: shared_with
                """);
        InMemoryTupleStore store = new InMemoryTupleStore();
        Instant expiresAt = Instant.parse("2027-01-01T00:05:00Z");
        store.addWithCond("connector", "c1", "shared_with", "user", "*", "",
                "not_expired", Map.of("expires_at", expiresAt.toString()));

        CheckEvaluator evaluator = new CheckEvaluator(store, new BuiltinConditionEvaluator());

        CheckEvalResult beforeExpiry = evaluator.evaluate("t1", schema,
                ObjectRef.of("connector", "c1"), "can_use", SubjectRef.of("user", "u1"),
                Map.of(), Instant.parse("2027-01-01T00:00:00Z"), EvalOptions.defaults());
        assertThat(beforeExpiry.allowed()).isTrue();
        assertThat(beforeExpiry.validUntil()).isEqualTo(expiresAt);

        CheckEvalResult afterExpiry = evaluator.evaluate("t1", schema,
                ObjectRef.of("connector", "c1"), "can_use", SubjectRef.of("user", "u1"),
                Map.of(), Instant.parse("2027-01-01T00:05:01Z"), EvalOptions.defaults());
        assertThat(afterExpiry.allowed()).isFalse();
    }

    @Test
    void detectsCyclesAndEnforcesDepthAndNodeLimits() {
        AuthzSchema schema = parser.parse("""
                schema 1.0
                type user
                type dept
                  relations
                    define parent: [dept]
                    define member: [user] or member from parent
                """);
        InMemoryTupleStore store = new InMemoryTupleStore();
        store.add("dept", "d1", "parent", "dept", "d2", "");
        store.add("dept", "d2", "parent", "dept", "d1", "");

        CheckEvaluator evaluator = new CheckEvaluator(store, new BuiltinConditionEvaluator());
        CheckEvalResult cycleRes = evaluator.evaluate("t1", schema,
                ObjectRef.of("dept", "d1"), "member", SubjectRef.of("user", "u1"),
                Map.of(), Instant.now(), EvalOptions.defaults());
        assertThat(cycleRes.allowed()).isFalse();

        // Deep chain exceeding maxDepth
        InMemoryTupleStore deep = new InMemoryTupleStore();
        for (int i = 0; i < 10; i++) {
            deep.add("dept", "d" + i, "parent", "dept", "d" + (i + 1), "");
        }
        CheckEvaluator deepEval = new CheckEvaluator(deep, new BuiltinConditionEvaluator());
        assertThatThrownBy(() -> deepEval.evaluate("t1", schema,
                ObjectRef.of("dept", "d0"), "member", SubjectRef.of("user", "u1"),
                Map.of(), Instant.now(), new EvalOptions(3, 200, 1000, false)))
                .isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("code", AuthzErrorCode.EVAL_LIMIT_EXCEEDED.getCode());
    }

    @Test
    void usesLeopardClosureShortcut() {
        AuthzSchema schema = parser.parse("""
                schema 1.0
                type user
                type dept
                  relations
                    define member: [user]
                type project
                  relations
                    define viewer: [dept#member]
                """);
        InMemoryTupleStore store = new InMemoryTupleStore();
        store.add("project", "p1", "viewer", "dept", "d10", "member");
        store.forcedClosure = Set.of("dept:d10#member");

        CheckEvaluator evaluator = new CheckEvaluator(store, new BuiltinConditionEvaluator());
        CheckEvalResult res = evaluator.evaluate("t1", schema,
                ObjectRef.of("project", "p1"), "viewer", SubjectRef.of("user", "alice"),
                Map.of(), Instant.now(), EvalOptions.defaults().withDebugTrace(true));
        assertThat(res.allowed()).isTrue();
        assertThat(res.trace()).anyMatch(s -> s.startsWith("CLOSURE_HIT"));
    }
}
