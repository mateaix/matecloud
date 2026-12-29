package vip.mate.agent.infrastructure.mcp.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * REST-to-MCP gateway adapter for Gitea, GitLab, and CNB code hosting platforms.
 */
@Component
public class GitRestGatewayAdapter implements ConnectorGatewayAdapter {

    private static final Pattern REPO_PATTERN = Pattern.compile("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$");

    private final ObjectMapper objectMapper;
    private final ConnectorGatewayHttpClient gatewayHttpClient;

    @Autowired
    public GitRestGatewayAdapter(ObjectMapper objectMapper, ConnectorGatewayHttpClient gatewayHttpClient) {
        this.objectMapper = objectMapper;
        this.gatewayHttpClient = gatewayHttpClient;
    }

    /** Convenience constructor for unit tests. */
    public GitRestGatewayAdapter(ConnectorSecurityPolicyService securityPolicy, ObjectMapper objectMapper) {
        this(objectMapper, new ConnectorGatewayHttpClient(securityPolicy));
    }

    @Override
    public Set<String> supportedKinds() {
        return Set.of("gitea", "gitlab", "cnb");
    }

    @Override
    public List<ConnectorToolDescriptor> listTools(ConnectorSpec spec) {
        return List.of(
                new ConnectorToolDescriptor("list_repos", "列出仓库", "查询当前令牌可访问的代码仓库列表",
                        "{\"type\":\"object\",\"properties\":{\"limit\":{\"type\":\"integer\"}}}", true, false, "L0"),
                new ConnectorToolDescriptor("get_repo", "查询仓库详情", "按 owner/repo 获取仓库元数据与默认分支",
                        "{\"type\":\"object\",\"properties\":{\"repo\":{\"type\":\"string\"}},\"required\":[\"repo\"]}", true, false, "L0"),
                new ConnectorToolDescriptor("list_issues", "列出议题", "查询指定仓库的 Issue 列表",
                        "{\"type\":\"object\",\"properties\":{\"repo\":{\"type\":\"string\"},\"state\":{\"type\":\"string\"}},\"required\":[\"repo\"]}", true, false, "L0"),
                new ConnectorToolDescriptor("list_pull_requests", "列出 PR/MR", "查询指定仓库的 Pull/Merge Request 列表",
                        "{\"type\":\"object\",\"properties\":{\"repo\":{\"type\":\"string\"}},\"required\":[\"repo\"]}", true, false, "L0"),
                new ConnectorToolDescriptor("create_issue", "创建议题", "在指定仓库创建新 Issue",
                        "{\"type\":\"object\",\"properties\":{\"repo\":{\"type\":\"string\"},\"title\":{\"type\":\"string\"},\"body\":{\"type\":\"string\"}},\"required\":[\"repo\",\"title\"]}", false, false, "L1")
        );
    }

    @Override
    public ConnectorProbeResult probe(ConnectorSpec spec) {
        long start = System.currentTimeMillis();
        String base = resolveBaseUrl(spec);
        if (base.isBlank()) {
            return new ConnectorProbeResult(spec.connectorId(), false, "ERROR",
                    "请配置有效的仓库服务 Base URL", 0L, 0, List.of(), "MISSING_URL", 0, "OK");
        }
        String checkUrl = switch (spec.kind()) {
            case "gitlab" -> base + "/api/v4/user";
            case "cnb" -> base + "/user";
            default -> base + "/api/v1/user";
        };
        try {
            ConnectorGatewayHttpClient.BoundedHttpResponse resp = sendGet(checkUrl, spec);
            long latency = System.currentTimeMillis() - start;
            if (resp.statusCode() == 401 || resp.statusCode() == 403) {
                return new ConnectorProbeResult(spec.connectorId(), false, "ERROR",
                        "认证失败 HTTP " + resp.statusCode(), latency, 0, List.of(), "AUTH_ERROR", resp.statusCode(), "EXPIRED");
            }
            boolean ok = resp.statusCode() >= 200 && resp.statusCode() < 300;
            List<ConnectorToolDescriptor> tools = listTools(spec);
            return new ConnectorProbeResult(spec.connectorId(), ok, ok ? "READY" : "ERROR",
                    ok ? spec.kind() + " REST 网关连通成功" : "HTTP " + resp.statusCode(),
                    latency, ok ? tools.size() : 0, ok ? tools : List.of(), ok ? "" : "HTTP_" + resp.statusCode(),
                    resp.statusCode(), "OK");
        } catch (Exception e) {
            return new ConnectorProbeResult(spec.connectorId(), false, "ERROR",
                    e.getMessage(), System.currentTimeMillis() - start, 0, List.of(), "PROBE_FAILED", 0, "OK");
        }
    }

    @Override
    public ConnectorToolInvokeResult invoke(ConnectorSpec spec, String toolName, Map<String, Object> args) {
        long start = System.currentTimeMillis();
        String base = resolveBaseUrl(spec);
        if (base.isBlank()) {
            return err(spec, toolName, "缺少 Base URL", start, "MISSING_URL");
        }
        String repo = String.valueOf(args.getOrDefault("repo", "")).trim();
        if (!"list_repos".equals(toolName) && !isValidRepoSlug(repo)) {
            return err(spec, toolName, "非法的仓库路径格式，必须为 owner/repo 且禁止路径穿越", start, "INVALID_REPO");
        }
        try {
            ConnectorGatewayHttpClient.BoundedHttpResponse resp = switch (toolName) {
                case "list_repos" -> sendGet(switch (spec.kind()) {
                    case "gitlab" -> base + "/api/v4/projects?membership=true&per_page=20";
                    case "cnb" -> base + "/user/repos?page_size=20";
                    default -> base + "/api/v1/user/repos?limit=20";
                }, spec);
                case "get_repo" -> sendGet(switch (spec.kind()) {
                    case "gitlab" -> base + "/api/v4/projects/" + enc(repo);
                    case "cnb" -> base + "/" + repo;
                    default -> base + "/api/v1/repos/" + repo;
                }, spec);
                case "list_issues" -> sendGet(switch (spec.kind()) {
                    case "gitlab" -> base + "/api/v4/projects/" + enc(repo) + "/issues?per_page=20";
                    case "cnb" -> base + "/" + repo + "/-/issues?page_size=20";
                    default -> base + "/api/v1/repos/" + repo + "/issues?limit=20";
                }, spec);
                case "list_pull_requests" -> sendGet(switch (spec.kind()) {
                    case "gitlab" -> base + "/api/v4/projects/" + enc(repo) + "/merge_requests?per_page=20";
                    case "cnb" -> base + "/" + repo + "/-/pulls?page_size=20";
                    default -> base + "/api/v1/repos/" + repo + "/pulls?limit=20";
                }, spec);
                case "create_issue" -> {
                    String title = String.valueOf(args.getOrDefault("title", ""));
                    String body = String.valueOf(args.getOrDefault("body", ""));
                    String url = switch (spec.kind()) {
                        case "gitlab" -> base + "/api/v4/projects/" + enc(repo) + "/issues";
                        case "cnb" -> base + "/" + repo + "/-/issues";
                        default -> base + "/api/v1/repos/" + repo + "/issues";
                    };
                    String json = objectMapper.writeValueAsString(
                            "gitlab".equals(spec.kind()) ? Map.of("title", title, "description", body)
                                    : Map.of("title", title, "body", body));
                    yield sendPost(url, json, spec);
                }
                default -> null;
            };
            if (resp == null) {
                return err(spec, toolName, "不支持的工具: " + toolName, start, "UNKNOWN_TOOL");
            }
            long latency = System.currentTimeMillis() - start;
            boolean ok = resp.statusCode() >= 200 && resp.statusCode() < 300;
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, ok,
                    resp.body(), !ok, false, latency, ok ? "" : "HTTP_" + resp.statusCode());
        } catch (Exception e) {
            return err(spec, toolName, e.getMessage(), start, "GATEWAY_ERROR");
        }
    }

    private ConnectorGatewayHttpClient.BoundedHttpResponse sendGet(String url, ConnectorSpec spec) throws Exception {
        gatewayHttpClient.validateSafeUrl(url, false, false, false);
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(spec.timeoutMs()))
                .header("Accept", "application/json")
                .GET();
        applyAuth(b, spec);
        return gatewayHttpClient.sendBounded(b.build());
    }

    private ConnectorGatewayHttpClient.BoundedHttpResponse sendPost(String url, String json, ConnectorSpec spec) throws Exception {
        gatewayHttpClient.validateSafeUrl(url, false, false, false);
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(spec.timeoutMs()))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
        applyAuth(b, spec);
        return gatewayHttpClient.sendBounded(b.build());
    }

    private boolean isValidRepoSlug(String repo) {
        if (repo == null || repo.isBlank() || repo.contains("..")) {
            return false;
        }
        return REPO_PATTERN.matcher(repo).matches();
    }

    private void applyAuth(HttpRequest.Builder b, ConnectorSpec spec) {
        String token = spec.credentials().getOrDefault("token",
                spec.credentials().getOrDefault("api_key", spec.oauthAccessToken()));
        if (!token.isBlank()) {
            if ("gitlab".equals(spec.kind())) {
                b.header("PRIVATE-TOKEN", token);
            } else if ("gitea".equals(spec.kind())) {
                b.header("Authorization", "token " + token);
            } else {
                b.header("Authorization", "Bearer " + token);
            }
        }
    }

    private String resolveBaseUrl(ConnectorSpec spec) {
        String raw = spec.credentials().getOrDefault("base_url", spec.endpointUrl());
        if (raw == null || raw.isBlank()) return "";
        return raw.trim().replaceAll("/+$", "").replaceAll("/api/v[14]$", "");
    }

    private String enc(String v) {
        return URLEncoder.encode(v == null ? "" : v, StandardCharsets.UTF_8);
    }

    private ConnectorToolInvokeResult err(ConnectorSpec spec, String tool, String msg, long start, String code) {
        return new ConnectorToolInvokeResult(spec.connectorId(), tool, false, msg, true, false,
                System.currentTimeMillis() - start, code);
    }
}
