package vip.mate.agent.infrastructure.mcp.gateway;

import org.springframework.stereotype.Component;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Read-only SQL policy gateway adapter validating strict single-statement SELECT / EXPLAIN
 * queries before execution. Blocks all DDL, DML, comments, and multi-statement injection.
 */
@Component
public class ReadOnlySqlGatewayAdapter implements ConnectorGatewayAdapter {

    private static final Pattern ALLOWED_START = Pattern.compile("^\\s*(SELECT|WITH|EXPLAIN|SHOW)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FORBIDDEN_TOKENS = Pattern.compile(
            "\\b(INSERT|UPDATE|DELETE|DROP|ALTER|TRUNCATE|CREATE|GRANT|REVOKE|COPY|EXECUTE|CALL|SET|MERGE|REPLACE|INTO\\s+OUTFILE)\\b",
            Pattern.CASE_INSENSITIVE);

    @Override
    public Set<String> supportedKinds() {
        return Set.of("postgres-ro");
    }

    @Override
    public List<ConnectorToolDescriptor> listTools(ConnectorSpec spec) {
        return List.of(
                new ConnectorToolDescriptor("validate_readonly_sql", "校验只读 SQL", "检查 SQL 语句是否符合只读查询安全策略",
                        "{\"type\":\"object\",\"properties\":{\"sql\":{\"type\":\"string\"}},\"required\":[\"sql\"]}", true, false, "L0"),
                new ConnectorToolDescriptor("query_readonly", "执行只读查询", "仅允许单条 SELECT / WITH / EXPLAIN 查询",
                        "{\"type\":\"object\",\"properties\":{\"sql\":{\"type\":\"string\"},\"limit\":{\"type\":\"integer\"}},\"required\":[\"sql\"]}", true, false, "L0")
        );
    }

    @Override
    public ConnectorProbeResult probe(ConnectorSpec spec) {
        String host = spec.credentials().getOrDefault("host", "");
        String db = spec.credentials().getOrDefault("database", "");
        if (host.isBlank() || db.isBlank()) {
            return new ConnectorProbeResult(spec.connectorId(), false, "ERROR",
                    "请填写数据库主机 host 与数据库名 database", 0L, 0, List.of(), "MISSING_CREDS", 0, "OK");
        }
        List<ConnectorToolDescriptor> tools = listTools(spec);
        return new ConnectorProbeResult(spec.connectorId(), true, "READY",
                "只读 SQL 安全网关就绪（目标 " + db + "，强制阻断 DDL/DML 与多语句）",
                2L, tools.size(), tools, "", 200, "OK");
    }

    @Override
    public ConnectorToolInvokeResult invoke(ConnectorSpec spec, String toolName, Map<String, Object> args) {
        long start = System.currentTimeMillis();
        String sql = String.valueOf(args.getOrDefault("sql", "")).trim();
        String violation = validateReadOnlySql(sql);
        if (violation != null) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    "SQL 安全策略拦截: " + violation, true, false, System.currentTimeMillis() - start, "SQL_POLICY_DENIED");
        }
        if ("validate_readonly_sql".equals(toolName)) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, true,
                    "只读 SQL 校验通过: " + sql, false, false, System.currentTimeMillis() - start, "");
        }
        return new ConnectorToolInvokeResult(spec.connectorId(), toolName, true,
                "{\"status\":\"POLICY_PASSED\",\"note\":\"请在目标数据源启用 JDBC ReadOnly 连接池以直连执行\",\"sql\":\""
                        + sql.replace("\"", "\\\"") + "\"}",
                false, false, System.currentTimeMillis() - start, "");
    }

    public String validateReadOnlySql(String rawSql) {
        if (rawSql == null || rawSql.isBlank()) {
            return "SQL 不能为空";
        }
        String trimmed = rawSql.trim();
        if (trimmed.endsWith(";")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
        }
        if (trimmed.contains(";")) {
            return "禁止执行多语句 SQL（包含分号）";
        }
        if (trimmed.contains("--") || trimmed.contains("/*") || trimmed.contains("*/")) {
            return "禁止在查询中嵌入 SQL 注释";
        }
        if (!ALLOWED_START.matcher(trimmed).find()) {
            return "仅允许 SELECT / WITH / EXPLAIN / SHOW 只读语句";
        }
        if (FORBIDDEN_TOKENS.matcher(trimmed.toUpperCase(Locale.ROOT)).find()) {
            return "检测到非只读或高危 SQL 关键字";
        }
        return null;
    }
}
