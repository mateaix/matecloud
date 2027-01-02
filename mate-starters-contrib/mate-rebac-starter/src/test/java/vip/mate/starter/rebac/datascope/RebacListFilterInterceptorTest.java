package vip.mate.starter.rebac.datascope;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RebacListFilterInterceptorTest {

    private final RebacListFilterInterceptor interceptor = new RebacListFilterInterceptor();

    @Test
    void wrapsOrConditionInParenthesesAndPreservesOrderByAndLimit() {
        String sql = "SELECT id, name FROM mate_agent_project WHERE status = 'ACTIVE' OR is_public = 1 ORDER BY created_at DESC LIMIT 10";
        String rewritten = interceptor.rewriteSql(sql, "id", List.of("p1", "p2"));
        assertThat(rewritten)
                .contains("(status = 'ACTIVE' OR is_public = 1) AND id IN ('p1', 'p2')")
                .contains("ORDER BY created_at DESC")
                .contains("LIMIT 10");
    }

    @Test
    void addsWhereClauseWhenAbsent() {
        String sql = "SELECT id FROM mate_agent_project ORDER BY id ASC";
        String rewritten = interceptor.rewriteSql(sql, "id", List.of("p1"));
        assertThat(rewritten)
                .contains("WHERE id IN ('p1')")
                .contains("ORDER BY id ASC");
    }

    @Test
    void emitsDenyAllWhenEmptyOrInvalidId() {
        String sql = "SELECT id FROM mate_agent_project WHERE deleted = 0";
        assertThat(interceptor.rewriteSql(sql, "id", List.of())).contains("1 = 0");
        assertThat(interceptor.rewriteSql(sql, "id", List.of("p1' OR '1'='1"))).contains("1 = 0");
        assertThat(interceptor.rewriteSql(sql, "id; DROP TABLE x", List.of("p1"))).contains("1 = 0");
    }

    @Test
    void tableMatchingUsesWordBoundary() {
        assertThat(RebacListFilterInterceptor.referencesIncludedTable(
                "SELECT * FROM mate_agent_project_member WHERE id = 1",
                new String[]{"mate_agent_project"})).isFalse();
        assertThat(RebacListFilterInterceptor.referencesIncludedTable(
                "SELECT * FROM mate_agent_project WHERE id = 1",
                new String[]{"mate_agent_project"})).isTrue();
    }
}
