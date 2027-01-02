package vip.mate.system.authz.domain.dsl;

import org.junit.jupiter.api.Test;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.system.authz.domain.adapter.port.BuiltinConditionEvaluator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DslParserAndValidatorTest {

    static final String FULL_MODEL = """
            schema 1.0

            // Users and AI agents
            type user
            type agent

            type tenant
              relations
                define admin: [user]
                define member: [user] or admin

            type dept
              relations
                define parent: [dept]
                define manager: [user]
                define member: [user] or manager or member from parent

            type group
              relations
                define owner: [user]
                define member: [user, dept#member] or owner

            type workspace
              relations
                define tenant: [tenant]
                define admin: [user] or admin from tenant
                define member: [user, dept#member, group#member] or admin

            type project
              relations
                define workspace: [workspace]
                define owner: [user] or admin from workspace
                define maintainer: [user, agent] or owner
                define viewer: [user, agent, dept#member, group#member] or maintainer or member from workspace
                define blocked: [user, agent]
                define can_read: viewer but not blocked
                define can_write: maintainer but not blocked
                define can_manage: owner but not blocked

            type connector
              relations
                define workspace: [workspace]
                define owner: [user]
                define shared_with: [user, dept#member, group#member, workspace#member, user:* with not_expired]
                define can_use: owner or shared_with or admin from workspace
                define can_edit: owner or admin from workspace
            """;

    private final DslParser parser = new DslParser();
    private final DslValidator validator = new DslValidator(new BuiltinConditionEvaluator());

    @Test
    void parsesAndValidatesFullSystemAndAgentSchema() {
        AuthzSchema schema = parser.parse(FULL_MODEL);
        validator.validate(schema);
        assertThat(schema.types()).containsKeys("user", "agent", "tenant", "dept", "group", "workspace", "project", "connector");
        assertThat(schema.relation("project", "can_read")).isNotNull();
        assertThat(schema.relation("connector", "shared_with")).isNotNull();
    }

    @Test
    void rejectsZeroHopCycle() {
        String dsl = """
                schema 1.0
                type doc
                  relations
                    define a: b
                    define b: a
                """;
        AuthzSchema schema = parser.parse(dsl);
        assertThatThrownBy(() -> validator.validate(schema))
                .isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("code", AuthzErrorCode.INVALID_DSL.getCode());
    }

    @Test
    void rejectsUnknownSubjectTypeAndUnsupportedCondition() {
        String unknownType = """
                schema 1.0
                type doc
                  relations
                    define viewer: [ghost]
                """;
        assertThatThrownBy(() -> validator.validate(parser.parse(unknownType)))
                .isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("code", AuthzErrorCode.INVALID_DSL.getCode());

        String badCond = """
                schema 1.0
                type user
                type doc
                  relations
                    define viewer: [user with eval_groovy]
                """;
        assertThatThrownBy(() -> validator.validate(parser.parse(badCond)))
                .isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("code", AuthzErrorCode.INVALID_DSL.getCode());
    }

    @Test
    void rejectsInvalidTtuTargetRelation() {
        String badTtu = """
                schema 1.0
                type folder
                  relations
                    define owner: [user]
                type user
                type doc
                  relations
                    define parent: [folder]
                    define viewer: missing_rel from parent
                """;
        assertThatThrownBy(() -> validator.validate(parser.parse(badTtu)))
                .isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("code", AuthzErrorCode.INVALID_DSL.getCode());
    }
}
