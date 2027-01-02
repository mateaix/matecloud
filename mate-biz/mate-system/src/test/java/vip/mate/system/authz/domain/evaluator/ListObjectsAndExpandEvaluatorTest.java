package vip.mate.system.authz.domain.evaluator;

import org.junit.jupiter.api.Test;
import vip.mate.base.authz.ObjectRef;
import vip.mate.base.authz.SubjectRef;
import vip.mate.system.authz.domain.adapter.port.BuiltinConditionEvaluator;
import vip.mate.system.authz.domain.dsl.AuthzSchema;
import vip.mate.system.authz.domain.dsl.DslParser;
import vip.mate.system.authz.domain.model.EvalOptions;
import vip.mate.system.authz.domain.model.EvalTreeNode;
import vip.mate.system.authz.domain.model.ListObjectsEvalResult;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ListObjectsAndExpandEvaluatorTest {

    private final DslParser parser = new DslParser();

    @Test
    void listObjectsRespectsExclusionAndScanBudget() {
        AuthzSchema schema = parser.parse("""
                schema 1.0
                type user
                type workspace
                  relations
                    define member: [user]
                type project
                  relations
                    define workspace: [workspace]
                    define viewer: [user] or member from workspace
                    define blocked: [user]
                    define can_read: viewer but not blocked
                """);
        CheckEvaluatorTest.InMemoryTupleStore store = new CheckEvaluatorTest.InMemoryTupleStore();
        store.add("workspace", "ws1", "member", "user", "alice", "");
        store.add("project", "p1", "workspace", "workspace", "ws1", "");
        store.add("project", "p2", "workspace", "workspace", "ws1", "");
        store.add("project", "p3", "workspace", "workspace", "ws1", "");
        store.add("project", "p2", "blocked", "user", "alice", "");

        CheckEvaluator checkEvaluator = new CheckEvaluator(store, new BuiltinConditionEvaluator());
        ListObjectsEvaluator listEval = new ListObjectsEvaluator(store, checkEvaluator);

        ListObjectsEvalResult full = listEval.listObjects("t1", schema, "project", "can_read",
                SubjectRef.of("user", "alice"), 100, Map.of(), Instant.now(), EvalOptions.defaults());
        assertThat(full.truncated()).isFalse();
        assertThat(full.objectIds()).containsExactlyInAnyOrder("p1", "p3");

        // Tight maxTuplesScanned triggers truncation.
        ListObjectsEvalResult capped = listEval.listObjects("t1", schema, "project", "can_read",
                SubjectRef.of("user", "alice"), 100, Map.of(), Instant.now(),
                new EvalOptions(15, 200, 2, false));
        assertThat(capped.truncated()).isTrue();
    }

    @Test
    void expandBuildsUsersetTree() {
        AuthzSchema schema = parser.parse("""
                schema 1.0
                type user
                type project
                  relations
                    define owner: [user]
                    define viewer: [user] or owner
                """);
        CheckEvaluatorTest.InMemoryTupleStore store = new CheckEvaluatorTest.InMemoryTupleStore();
        store.add("project", "p1", "owner", "user", "alice", "");
        store.add("project", "p1", "viewer", "user", "bob", "");

        ExpandEvaluator expandEval = new ExpandEvaluator(store);
        EvalTreeNode tree = expandEval.expand("t1", schema, ObjectRef.of("project", "p1"), "viewer", EvalOptions.defaults());
        assertThat(tree.nodeType()).isEqualTo("UNION");
        assertThat(tree.children()).hasSize(2);
    }
}
