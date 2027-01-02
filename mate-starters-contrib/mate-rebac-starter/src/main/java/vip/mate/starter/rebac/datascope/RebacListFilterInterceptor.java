package vip.mate.starter.rebac.datascope;

import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

import java.lang.reflect.Field;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * MyBatis Plus {@link InnerInterceptor} rewriting SELECT queries using JSqlParser AST
 * to enforce ReBAC object-level filtering (RFC-065 P0-3).
 *
 * <p>NEVER concatenates raw SQL strings: wraps existing {@code WHERE} predicates in
 * parentheses before AND-ing {@code id IN (...)} (or {@code 1 = 0} fail-closed), so:
 * <ul>
 *   <li>{@code ORDER BY / GROUP BY / LIMIT} remain syntactically valid</li>
 *   <li>{@code WHERE a = 1 OR b = 2} becomes {@code WHERE (a = 1 OR b = 2) AND id IN (...)}</li>
 * </ul>
 *
 * <p>Ordered at {@code @Order(25)}: after {@code TenantLineInterceptor (@Order(10))} and
 * {@code DataScopeInterceptor (@Order(20))}, before pagination.
 */
@Slf4j
public class RebacListFilterInterceptor implements InnerInterceptor {

    private static final Pattern SAFE_ID = Pattern.compile("^[A-Za-z0-9_-]{1,128}$");
    private static final Pattern SAFE_COLUMN = Pattern.compile("^[A-Za-z_][A-Za-z0-9_.]{0,63}$");

    @Override
    public void beforeQuery(Executor executor, MappedStatement ms,
                            Object parameter, RowBounds rowBounds,
                            ResultHandler resultHandler, BoundSql boundSql) throws SQLException {
        RebacListFilterContext ctx = RebacListFilterHolder.get();
        if (ctx == null || ctx.truncated()) {
            // Strategy B (truncated): caller uses RebacPageFetcher batchCheck loop instead.
            return;
        }
        String originalSql = boundSql.getSql();
        if (!referencesIncludedTable(originalSql, ctx.includeTables())) {
            return;
        }
        String rewritten = rewriteSql(originalSql, ctx.idColumn(), ctx.allowedObjectIds());
        try {
            Field sqlField = BoundSql.class.getDeclaredField("sql");
            sqlField.setAccessible(true);
            sqlField.set(boundSql, rewritten);
        } catch (Exception e) {
            throw new SQLException("Failed to rewrite SQL with ReBAC filter (fail-closed)", e);
        }
    }

    /**
     * Rewrites {@code originalSql} via JSqlParser AST. Package-private/public for direct unit testing.
     */
    public String rewriteSql(String originalSql, String idColumn, List<String> allowedIds) {
        try {
            Statement stmt = CCJSqlParserUtil.parse(originalSql);
            if (!(stmt instanceof Select select) || !(select.getSelectBody() instanceof PlainSelect plainSelect)) {
                throw new IllegalArgumentException("Unsupported SQL statement for @RebacListFilter");
            }
            Expression predicate = buildPredicate(idColumn, allowedIds);
            Expression existingWhere = plainSelect.getWhere();
            if (existingWhere == null) {
                plainSelect.setWhere(predicate);
            } else {
                plainSelect.setWhere(new AndExpression(new ParenthesedExpressionList<>(existingWhere), predicate));
            }
            return select.toString();
        } catch (Exception e) {
            log.error("[rebac] JSqlParser rewrite failed (fail-closed): {}", e.getMessage());
            throw new IllegalStateException("Failed to apply ReBAC SQL filter safely: " + e.getMessage(), e);
        }
    }

    private static Expression buildPredicate(String idColumn, List<String> allowedIds) {
        if (idColumn == null || !SAFE_COLUMN.matcher(idColumn.trim()).matches()) {
            return denyAll();
        }
        if (allowedIds == null || allowedIds.isEmpty()) {
            return denyAll();
        }
        List<Expression> values = new ArrayList<>(allowedIds.size());
        for (String id : allowedIds) {
            if (id == null || !SAFE_ID.matcher(id.trim()).matches()) {
                log.warn("[rebac] Rejected invalid object id in @RebacListFilter (fail-closed): {}", id);
                return denyAll();
            }
            values.add(new StringValue(id.trim()));
        }
        InExpression in = new InExpression();
        in.setLeftExpression(new Column(idColumn.trim()));
        in.setRightExpression(new ParenthesedExpressionList<>(values));
        return in;
    }

    private static Expression denyAll() {
        EqualsTo eq = new EqualsTo();
        eq.setLeftExpression(new LongValue(1));
        eq.setRightExpression(new LongValue(0));
        return eq;
    }

    static boolean referencesIncludedTable(String sql, String[] includeTables) {
        if (includeTables == null || includeTables.length == 0) {
            return true;
        }
        if (sql == null) {
            return false;
        }
        String lower = sql.toLowerCase();
        for (String table : includeTables) {
            if (table == null || table.isBlank()) {
                continue;
            }
            if (Pattern.compile("\\b" + Pattern.quote(table.toLowerCase()) + "\\b").matcher(lower).find()) {
                return true;
            }
        }
        return false;
    }
}
