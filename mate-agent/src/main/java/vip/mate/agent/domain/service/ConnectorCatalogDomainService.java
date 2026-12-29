package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.valobj.ConnectorCatalogEntry;
import vip.mate.agent.domain.model.valobj.ConnectorCategorySummary;
import vip.mate.agent.domain.model.valobj.ConnectorCredentialField;
import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Pure domain catalog of 40 curated enterprise, SaaS, developer, ops, knowledge,
 * office, calendar, travel, search, and media connectors with dynamic credential schemas.
 */
public class ConnectorCatalogDomainService {

    private static final List<CategoryMeta> CATEGORY_ORDER = List.of(
            new CategoryMeta("office", "办公协作", "Office & IM"),
            new CategoryMeta("knowledge", "知识文档", "Knowledge Base"),
            new CategoryMeta("engineering", "研发工程", "Engineering"),
            new CategoryMeta("ops", "运维观测", "Ops & Cloud"),
            new CategoryMeta("productivity", "效率工具", "Productivity"),
            new CategoryMeta("calendar", "日程邮件", "Calendar & Mail"),
            new CategoryMeta("travel", "出行地图", "Travel & Maps"),
            new CategoryMeta("media", "资讯内容", "Media & Search"),
            new CategoryMeta("self_hosted", "自托管引擎", "Self-Hosted AI")
    );

    private record CategoryMeta(String code, String nameZh, String nameEn) {}

    private static final List<ConnectorCatalogEntry> CATALOG = buildCatalog();

    public List<ConnectorCatalogEntry> listAll() {
        return CATALOG;
    }

    public List<ConnectorCatalogEntry> search(String category, String query) {
        String cat = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return CATALOG.stream().filter(entry -> {
            if (!cat.isEmpty() && !"all".equals(cat) && !entry.category().equalsIgnoreCase(cat)) {
                return false;
            }
            if (q.isEmpty()) {
                return true;
            }
            return entry.kind().toLowerCase(Locale.ROOT).contains(q)
                    || entry.name().toLowerCase(Locale.ROOT).contains(q)
                    || entry.nameZh().toLowerCase(Locale.ROOT).contains(q)
                    || entry.description().toLowerCase(Locale.ROOT).contains(q)
                    || entry.tags().stream().anyMatch(t -> t.toLowerCase(Locale.ROOT).contains(q));
        }).toList();
    }

    public Optional<ConnectorCatalogEntry> findByKind(String kind) {
        if (kind == null || kind.isBlank()) {
            return Optional.empty();
        }
        String k = kind.trim().toLowerCase(Locale.ROOT);
        return CATALOG.stream().filter(e -> e.kind().equalsIgnoreCase(k)).findFirst();
    }

    public List<ConnectorCategorySummary> summarizeCategories() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (ConnectorCatalogEntry entry : CATALOG) {
            counts.merge(entry.category(), 1, Integer::sum);
        }
        List<ConnectorCategorySummary> out = new ArrayList<>();
        for (CategoryMeta meta : CATEGORY_ORDER) {
            int c = counts.getOrDefault(meta.code(), 0);
            if (c > 0) {
                out.add(new ConnectorCategorySummary(meta.code(), meta.nameZh(), meta.nameEn(), c));
            }
        }
        return out;
    }

    private static ConnectorCredentialField apiKeyField(String placeholder, String help) {
        return new ConnectorCredentialField("api_key", "API Key", "API Key", "password",
                true, true, placeholder, "", help);
    }

    private static ConnectorCredentialField tokenField(String labelZh, String placeholder, String help) {
        return new ConnectorCredentialField("token", "Access Token", labelZh, "password",
                true, true, placeholder, "", help);
    }

    private static ConnectorCredentialField baseUrlField(String defaultUrl, String placeholder) {
        return new ConnectorCredentialField("base_url", "Base URL", "服务地址", "url",
                true, false, placeholder, defaultUrl, "填写可访问的 HTTPS 服务地址");
    }

    private static List<ConnectorCatalogEntry> buildCatalog() {
        return List.of(
                // === 研发工程 (engineering) ===
                new ConnectorCatalogEntry("github", "GitHub", "GitHub 代码托管", "engineering",
                        ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://api.githubcopilot.com/mcp/", "仓库检索、PR 评审、Issue 与 Actions 自动化协作",
                        "github", "#181717",
                        List.of(tokenField("Personal Access Token", "ghp_xxxx", "建议仅勾选 repo、read:org 最小权限")),
                        "https://github.com/settings/tokens", "https://docs.github.com/en/authentication",
                        "在 GitHub Settings → Developer settings 创建 Fine-grained PAT", true,
                        List.of("git", "pr", "issue", "code")),
                new ConnectorCatalogEntry("gitlab", "GitLab", "GitLab 企业代码库", "engineering",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://gitlab.com/api/v4", "MR 评审、流水线状态巡检与议题追踪",
                        "gitlab", "#fc6d26",
                        List.of(
                                baseUrlField("https://gitlab.com", "https://gitlab.example.com"),
                                tokenField("Private Token", "glpat-xxxx", "需包含 api 或 read_api 权限")
                        ),
                        "https://gitlab.com/-/user_settings/personal_access_tokens", "https://docs.gitlab.com/ee/user/profile/personal_access_tokens.html",
                        "支持公有云与私有部署 GitLab 实例", true,
                        List.of("git", "ci", "mr")),
                new ConnectorCatalogEntry("gitea", "Gitea", "Gitea 私有代码托管", "engineering",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, ConnectorTransportType.GATEWAY,
                        "", "内网 Gitea 仓库、PR 合并检查与 Release 管理",
                        "gitea", "#609926",
                        List.of(
                                baseUrlField("", "https://gitea.internal.example.com"),
                                tokenField("Access Token", "输入 Gitea 访问令牌", "在用户设置 → 应用中生成")
                        ),
                        "", "https://docs.gitea.com/development/api-usage",
                        "私有部署实例通过网关代理接入", false,
                        List.of("git", "self-hosted")),
                new ConnectorCatalogEntry("cnb", "CNB", "CNB 云原生构建", "engineering",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://api.cnb.cool", "云原生仓库、流水线构建触发与制品查询",
                        "cnb", "#0052d9",
                        List.of(
                                new ConnectorCredentialField("slug", "Repo Slug", "仓库路径", "text", false, false, "org/repo", "", "可选默认仓库"),
                                tokenField("访问令牌", "输入 CNB Token", "在个人中心访问令牌处创建")
                        ),
                        "https://cnb.cool/profile/token", "https://docs.cnb.cool",
                        "支持代码托管与云原生 CI/CD 巡检", true,
                        List.of("ci", "git", "cloud")),
                new ConnectorCatalogEntry("jira", "Jira", "Jira 项目管理", "engineering",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "", "敏捷看板、缺陷工单流转与迭代燃尽追踪",
                        "jira", "#0052cc",
                        List.of(
                                baseUrlField("", "https://your-org.atlassian.net"),
                                new ConnectorCredentialField("email", "Email", "登录邮箱", "text", true, false, "name@company.com", "", "Atlassian 账号邮箱"),
                                apiKeyField("ATATT3x...", "在 Atlassian 安全设置生成 API Token")
                        ),
                        "https://id.atlassian.com/manage-profile/security/api-tokens", "https://developer.atlassian.com/cloud/jira/platform/rest/v3/",
                        "使用邮箱 + API Token Basic 认证接入", true,
                        List.of("issue", "agile", "ticket")),
                new ConnectorCatalogEntry("linear", "Linear", "Linear 研发协作", "engineering",
                        ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://mcp.linear.app/mcp", "现代化 Issue 追踪、Cycle 规划与 Roadmap 查询",
                        "linear", "#5e6ad2",
                        List.of(apiKeyField("lin_api_xxxx", "在 Linear Workspace Settings → API 创建 Key")),
                        "https://linear.app/settings/api", "https://linear.app/docs/mcp",
                        "原生支持 MCP Streamable HTTP 协议", true,
                        List.of("issue", "roadmap", "mcp")),
                new ConnectorCatalogEntry("sentry", "Sentry", "Sentry 异常监控", "engineering",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://mcp.sentry.dev/mcp", "线上堆栈告警聚合、根因定位与 Release 对比",
                        "sentry", "#362d59",
                        List.of(
                                new ConnectorCredentialField("org", "Organization", "组织标识", "text", true, false, "my-org", "", "Sentry 组织 slug"),
                                tokenField("Auth Token", "sntrys_xxxx", "需具备 event:read 与 project:read 权限")
                        ),
                        "https://sentry.io/settings/account/api/auth-tokens/", "https://docs.sentry.io",
                        "一键接入异常追踪，辅助 SRE 自动归因", true,
                        List.of("error", "trace", "sre")),
                new ConnectorCatalogEntry("context7", "Context7", "Context7 文档检索", "engineering",
                        ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://mcp.context7.com/mcp", "实时拉取最新版开源框架与 SDK 官方文档上下文",
                        "context7", "#059669",
                        List.of(new ConnectorCredentialField("api_key", "API Key", "API Key（可选）", "password",
                                false, true, "ctx7sk-xxxx", "", "留空可使用公共额度")),
                        "https://context7.com/dashboard", "https://context7.com",
                        "解决大模型训练语料过时导致 API 幻觉", true,
                        List.of("docs", "sdk", "mcp")),

                // === 办公协作 (office) ===
                new ConnectorCatalogEntry("feishu", "Feishu", "飞书办公套件", "office",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, ConnectorTransportType.GATEWAY,
                        "https://open.feishu.cn/open-apis", "云文档读写、多维表格、审批卡片与群消息通知",
                        "feishu", "#3370ff",
                        List.of(
                                new ConnectorCredentialField("app_id", "App ID", "应用 App ID", "text", true, false, "cli_xxxx", "", "飞书开放平台自建应用"),
                                new ConnectorCredentialField("app_secret", "App Secret", "应用 Secret", "password", true, true, "输入 App Secret", "", "加密保存，仅用于服务端换取租户令牌")
                        ),
                        "https://open.feishu.cn/app", "https://open.feishu.cn/document/",
                        "在飞书开放平台创建企业自建应用并开通文档/消息权限", true,
                        List.of("im", "doc", "approval")),
                new ConnectorCatalogEntry("wecom", "WeCom", "企业微信", "office",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, ConnectorTransportType.GATEWAY,
                        "https://qyapi.weixin.qq.com", "企业微信群机器人、智能表格、微盘与审批回调",
                        "wecom", "#07c160",
                        List.of(
                                new ConnectorCredentialField("corp_id", "Corp ID", "企业 ID", "text", true, false, "wwxxxx", "", "企业微信后台获取"),
                                new ConnectorCredentialField("corp_secret", "Secret", "应用 Secret", "password", true, true, "输入应用 Secret", "", "AES-256-GCM 密文存储")
                        ),
                        "https://work.weixin.qq.com/wework_admin/frame", "https://developer.work.weixin.qq.com/document/",
                        "配置应用 Secret 或 Webhook 用于群协同", true,
                        List.of("im", "approval", "oa")),
                new ConnectorCatalogEntry("dingtalk", "DingTalk", "钉钉办公平台", "office",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, ConnectorTransportType.GATEWAY,
                        "https://api.dingtalk.com", "ActionCard 审批、钉钉文档、待办事项与考勤日程",
                        "dingtalk", "#0089ff",
                        List.of(
                                new ConnectorCredentialField("app_key", "AppKey", "Client ID / AppKey", "text", true, false, "dingxxxx", "", "钉钉开放平台应用凭证"),
                                new ConnectorCredentialField("app_secret", "AppSecret", "Client Secret", "password", true, true, "输入 AppSecret", "", "仅加密保存")
                        ),
                        "https://open-dev.dingtalk.com", "https://open.dingtalk.com/document/",
                        "支持钉钉 Stream 模式与 OpenAPI 双通道", true,
                        List.of("im", "doc", "todo")),
                new ConnectorCatalogEntry("slack", "Slack", "Slack 团队协作", "office",
                        ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://slack.com/api", "频道消息检索、线程回复与告警通知联动",
                        "slack", "#4a154b",
                        List.of(tokenField("Bot User OAuth Token", "xoxb-xxxx", "需包含 channels:history、chat:write")),
                        "https://api.slack.com/apps", "https://api.slack.com/docs",
                        "在 Slack App OAuth & Permissions 中获取 Bot Token", true,
                        List.of("im", "channel", "bot")),
                new ConnectorCatalogEntry("tencent-docs", "Tencent Docs", "腾讯文档", "office",
                        ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://docs.qq.com/openapi", "在线 Word/Excel/幻灯片检索、读写与协作评论",
                        "tencent-docs", "#1d6eff",
                        List.of(tokenField("访问令牌", "输入腾讯文档 Token", "通过授权中心快捷获取")),
                        "https://docs.qq.com", "https://docs.qq.com/open/document/",
                        "支持跨文档摘要与结构化表格读写", true,
                        List.of("doc", "sheet")),
                new ConnectorCatalogEntry("tencent-meeting", "Tencent Meeting", "腾讯会议", "office",
                        ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://api.meeting.qq.com", "会议预约、录制纪要拉取与待办自动沉淀",
                        "tencent-meeting", "#006eff",
                        List.of(tokenField("访问令牌", "输入腾讯会议 Token", "需具备会议与录制读取权限")),
                        "https://meeting.tencent.com", "https://cloud.tencent.com/document/product/1095",
                        "自动同步会议纪要至智能体记忆库", true,
                        List.of("meeting", "minutes")),
                new ConnectorCatalogEntry("kdocs", "WPS KDocs", "金山文档", "office",
                        ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://openapi.wps.cn", "金山云文档检索、多维表与 PDF 导出",
                        "kdocs", "#d93025",
                        List.of(tokenField("访问令牌", "输入金山文档 Token", "在开放平台完成应用授权")),
                        "https://open.wps.cn", "https://open.wps.cn/docs/",
                        "连接企业 WPS 文档中心与轻维表", true,
                        List.of("doc", "wps")),
                new ConnectorCatalogEntry("tencent-lexiang", "Lexiang", "腾讯乐享", "office",
                        ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://lxapi.lexiangla.com", "企业知识库、内部问答与公告协作",
                        "tencent-lexiang", "#2b7de9",
                        List.of(apiKeyField("输入乐享 API Key", "在乐享管理后台开放接口获取")),
                        "https://lexiangla.com", "https://lexiangla.com/open",
                        "赋能内部制度与 FAQ 智能问答", true,
                        List.of("faq", "wiki")),
                new ConnectorCatalogEntry("tencent-weiyun", "Weiyun", "腾讯微云", "office",
                        ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://api.weiyun.com", "云盘文件目录检索、分享链接与素材读取",
                        "tencent-weiyun", "#2980ff",
                        List.of(tokenField("访问令牌", "输入微云 Token", "仅授予只读目录更安全")),
                        "https://www.weiyun.com", "https://www.weiyun.com",
                        "适合作为个人素材与归档检索源", true,
                        List.of("drive", "file")),

                // === 知识文档 (knowledge) ===
                new ConnectorCatalogEntry("notion", "Notion", "Notion 知识库", "knowledge",
                        ConnectorAuthKind.OAUTH2, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://mcp.notion.com/mcp", "页面搜索、Database 查询与项目文档自动归档",
                        "notion", "#111827",
                        List.of(tokenField("Internal Integration Secret", "ntn_xxxx / secret_xxxx", "也可使用下方 OAuth2 一键授权")),
                        "https://www.notion.so/my-integrations", "https://developers.notion.com/docs/mcp",
                        "支持 OAuth2 授权或 Internal Integration Secret", true,
                        List.of("wiki", "database", "mcp")),
                new ConnectorCatalogEntry("confluence", "Confluence", "Confluence 维基", "knowledge",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "", "技术方案文档、ADR 架构决策记录与空间检索",
                        "confluence", "#172b4d",
                        List.of(
                                baseUrlField("", "https://your-org.atlassian.net/wiki"),
                                new ConnectorCredentialField("email", "Email", "登录邮箱", "text", true, false, "name@company.com", "", ""),
                                apiKeyField("ATATT3x...", "Atlassian API Token")
                        ),
                        "https://id.atlassian.com/manage-profile/security/api-tokens", "https://developer.atlassian.com/cloud/confluence/rest/v2/",
                        "将团队技术规范与 runbook 注入专家上下文", true,
                        List.of("wiki", "adr", "docs")),
                new ConnectorCatalogEntry("yuque", "Yuque", "语雀知识库", "knowledge",
                        ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://www.yuque.com/api/v2", "语雀团队空间、文档目录与 Markdown 正文读取",
                        "yuque", "#25b864",
                        List.of(tokenField("Yuque Token", "输入语雀 Personal Token", "在账户设置 → Token 中创建")),
                        "https://www.yuque.com/settings/tokens", "https://www.yuque.com/yuque/developer/api",
                        "中文技术团队高频知识库接入", true,
                        List.of("wiki", "markdown")),
                new ConnectorCatalogEntry("ragflow", "RAGFlow", "RAGFlow 知识引擎", "knowledge",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, ConnectorTransportType.GATEWAY,
                        "", "深度文档解析、混合向量召回与溯源切片引用",
                        "ragflow", "#165dff",
                        List.of(
                                baseUrlField("", "https://ragflow.example.com"),
                                apiKeyField("ragflow-xxxx", "在 RAGFlow API 设置页获取"),
                                new ConnectorCredentialField("dataset_ids", "Dataset IDs", "默认知识库 ID", "tags", false, false, "按回车添加多个 ID", "", "留空则搜索全部有权限知识库")
                        ),
                        "", "https://ragflow.io/docs/dev/http_api_reference",
                        "支持私有部署 RAGFlow 集群高精准度召回", false,
                        List.of("rag", "vector", "pdf")),
                new ConnectorCatalogEntry("weknora", "WeKnora", "WeKnora 企业检索", "knowledge",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, ConnectorTransportType.GATEWAY,
                        "", "多模态企业知识库问答、图谱与重排检索",
                        "weknora", "#0ea5e9",
                        List.of(
                                baseUrlField("", "https://weknora.example.com"),
                                apiKeyField("输入 API Key", "企业知识库访问密钥"),
                                new ConnectorCredentialField("kb_id", "KB ID", "知识库标识", "text", false, false, "kb_default", "", "指定默认检索空间")
                        ),
                        "", "https://github.com",
                        "适合私有化部署的多模态知识库引擎", false,
                        List.of("rag", "multimodal")),
                new ConnectorCatalogEntry("youdao-note", "Youdao Note", "有道云笔记", "knowledge",
                        ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://note.youdao.com/yws/api", "个人笔记检索、剪藏整理与草稿同步",
                        "youdao-note", "#e11d48",
                        List.of(tokenField("访问令牌", "输入有道云笔记 Token", "")),
                        "https://note.youdao.com", "https://note.youdao.com",
                        "轻松将日常笔记沉淀到长期记忆", true,
                        List.of("note", "wiki")),
                new ConnectorCatalogEntry("obsidian", "Obsidian", "Obsidian 本地库", "knowledge",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.STDIO, ConnectorTransportType.STDIO,
                        "", "双向链接 Markdown 知识图谱与本地 Vault 检索",
                        "obsidian", "#7c3aed",
                        List.of(
                                new ConnectorCredentialField("vault_path", "Vault Path", "Vault 目录", "text", true, false, "/path/to/vault", "", "受白名单策略保护的本地路径"),
                                new ConnectorCredentialField("read_only", "Read Only", "只读模式", "select", false, false, "", "true", "默认只读防误删", List.of("true", "false"))
                        ),
                        "", "https://obsidian.md",
                        "通过受控 MCP 进程访问本地笔记库", false,
                        List.of("markdown", "local")),
                new ConnectorCatalogEntry("openalex", "OpenAlex", "OpenAlex 学术图谱", "knowledge",
                        ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://api.openalex.org", "全球论文、引用关系、机构与学者知识图谱检索",
                        "openalex", "#0f766e",
                        List.of(new ConnectorCredentialField("api_key", "Mailto / Key", "礼貌池邮箱或 Key", "text", false, false, "researcher@org.com", "", "填写邮箱可享更高 API 速率")),
                        "https://openalex.org", "https://docs.openalex.org",
                        "科研与技术调研的开放学术索引", true,
                        List.of("paper", "academic")),

                // === 运维观测 (ops) ===
                new ConnectorCatalogEntry("prometheus", "Prometheus", "Prometheus 指标", "ops",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.INTERNAL, ConnectorTransportType.INTERNAL,
                        "", "PromQL 时序查询、SLO 燃尽率与告警规则巡检",
                        "prometheus", "#e6522c",
                        List.of(
                                new ConnectorCredentialField("base_url", "Server URL", "Prometheus 地址", "url", false, false, "http://prometheus:9090", "", "留空使用内置监控通道"),
                                new ConnectorCredentialField("bearer_token", "Bearer Token", "鉴权令牌（可选）", "password", false, true, "输入 Bearer Token", "", "")
                        ),
                        "", "https://prometheus.io/docs/prometheus/latest/querying/api/",
                        "支持内置观测桥接与外部集群只读查询", false,
                        List.of("metrics", "slo", "alert")),
                new ConnectorCatalogEntry("grafana", "Grafana", "Grafana 监控看板", "ops",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "", "面板指标查询、告警静默分析与值班快照",
                        "grafana", "#f46800",
                        List.of(
                                baseUrlField("", "https://grafana.example.com"),
                                apiKeyField("glsa_xxxx", "Service Account Token（建议只读 Viewer）")
                        ),
                        "", "https://grafana.com/docs/grafana/latest/developers/http_api/",
                        "结合日志与指标加速故障定位", false,
                        List.of("dashboard", "alert")),
                new ConnectorCatalogEntry("nacos", "Nacos", "Nacos 注册配置中心", "ops",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.INTERNAL, ConnectorTransportType.INTERNAL,
                        "", "微服务实例健康巡检、灰度路由与脱敏配置比对",
                        "nacos", "#2388ff",
                        List.of(
                                new ConnectorCredentialField("server_addr", "Server Addr", "Nacos 地址", "text", false, false, "nacos:8848", "", "留空复用当前集群配置"),
                                new ConnectorCredentialField("namespace", "Namespace", "命名空间", "text", false, false, "public", "public", "")
                        ),
                        "", "https://nacos.io/docs/",
                        "内置微服务只读巡检，敏感配置自动脱敏", false,
                        List.of("registry", "config", "cloud")),
                new ConnectorCatalogEntry("kubernetes", "Kubernetes", "K8s 集群观测", "ops",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, ConnectorTransportType.GATEWAY,
                        "", "Pod/Deployment/Event 状态只读排查与日志采集",
                        "kubernetes", "#326ce5",
                        List.of(
                                baseUrlField("", "https://k8s-api.example.com"),
                                tokenField("ServiceAccount Token", "eyJhbGciOi...", "严禁授予 cluster-admin，仅授权只读 RBAC")
                        ),
                        "", "https://kubernetes.io/docs/reference/access-authn-authz/",
                        "写操作（扩缩容/重启）自动受 L2 HITL 门禁拦截", false,
                        List.of("k8s", "pod", "sre")),
                new ConnectorCatalogEntry("alibabacloud", "Alibaba Cloud", "阿里云 OpenAPI", "ops",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, ConnectorTransportType.GATEWAY,
                        "https://openapi.aliyuncs.com", "ECS/RDS/SLS/MSE 资源状态巡检与账单摘要",
                        "alibabacloud", "#ff6a00",
                        List.of(
                                new ConnectorCredentialField("access_key_id", "AccessKey ID", "RAM AccessKey ID", "text", true, false, "LTAI5t...", "", "请使用最小权限 RAM 子账号"),
                                new ConnectorCredentialField("access_key_secret", "AccessKey Secret", "RAM AccessKey Secret", "password", true, true, "输入 Secret", "", "AES-256-GCM 密文存储")
                        ),
                        "https://ram.console.aliyun.com/users", "https://help.aliyun.com/document_detail/315721.html",
                        "推荐使用 ReadOnlyAccess RAM 策略", true,
                        List.of("cloud", "sls", "ecs")),

                // === 效率工具 (productivity) ===
                new ConnectorCatalogEntry("dida365", "TickTick / Dida365", "滴答清单", "productivity",
                        ConnectorAuthKind.OAUTH2, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://api.dida365.com/open/v1", "个人与团队任务清单、番茄钟与截止提醒管理",
                        "dida365", "#4772fa",
                        List.of(tokenField("OpenAPI Token", "输入滴答清单 Token", "可通过下方 OAuth2 授权")),
                        "https://developer.dida365.com", "https://developer.dida365.com/docs/openapi.md",
                        "让智能体帮你拆解并同步每日待办", true,
                        List.of("todo", "task")),
                new ConnectorCatalogEntry("fetch", "HTTP Fetch", "网页抓取 MCP", "productivity",
                        ConnectorAuthKind.NONE, ConnectorMcpMode.GATEWAY, ConnectorTransportType.GATEWAY,
                        "", "安全抓取公开网页并转换为干净 Markdown 正文（强制 SSRF 校验）",
                        "fetch", "#0284c7",
                        List.of(new ConnectorCredentialField("max_length", "Max Length", "最大字符数", "text", false, false, "16000", "16000", "防止超长网页撑爆上下文")),
                        "", "https://modelcontextprotocol.io",
                        "无需密钥，仅允许抓取公网 HTTP/HTTPS 地址", false,
                        List.of("web", "markdown", "mcp")),
                new ConnectorCatalogEntry("postgres-ro", "PostgreSQL RO", "数据库只读查询", "productivity",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, ConnectorTransportType.GATEWAY,
                        "", "只读 SQL 分析、Schema 自省与慢查询诊断",
                        "postgres-ro", "#336791",
                        List.of(
                                new ConnectorCredentialField("host", "Host", "数据库主机", "text", true, false, "db.internal", "", ""),
                                new ConnectorCredentialField("database", "Database", "数据库名", "text", true, false, "analytics", "", ""),
                                new ConnectorCredentialField("username", "Username", "只读账号", "text", true, false, "ro_agent", "", "仅允许 SELECT 权限账号"),
                                new ConnectorCredentialField("password", "Password", "密码", "password", true, true, "输入密码", "", "")
                        ),
                        "", "https://www.postgresql.org/docs/",
                        "强烈建议绑定数据库只读账号并开启网关脱敏", false,
                        List.of("sql", "db", "analytics")),

                // === 日程邮件 (calendar) ===
                new ConnectorCatalogEntry("caldav", "CalDAV", "CalDAV 通用日历", "calendar",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, ConnectorTransportType.GATEWAY,
                        "", "标准 CalDAV 日历事件查询、空闲时段检测与日程创建",
                        "caldav", "#ea580c",
                        List.of(
                                baseUrlField("", "https://caldav.icloud.com"),
                                new ConnectorCredentialField("username", "Username", "账号邮箱", "text", true, false, "user@example.com", "", ""),
                                new ConnectorCredentialField("password", "App Password", "应用专用密码", "password", true, true, "输入应用专用密码", "", "请勿填写登录主密码")
                        ),
                        "", "https://datatracker.ietf.org/doc/html/rfc4791",
                        "兼容 iCloud、Nextcloud、Fastmail 等标准日历服务", false,
                        List.of("calendar", "ics", "schedule")),
                new ConnectorCatalogEntry("qq-mail", "IMAP Mail", "企业/QQ 邮箱 (IMAP)", "calendar",
                        ConnectorAuthKind.IMAP_APP_PASSWORD, ConnectorMcpMode.GATEWAY, ConnectorTransportType.GATEWAY,
                        "imaps://imap.qq.com:993", "IMAP 收件检索、摘要提炼与草稿生成（支持 QQ/163/企业邮）",
                        "qq-mail", "#2563eb",
                        List.of(
                                new ConnectorCredentialField("imap_host", "IMAP Host", "IMAP 服务器", "text", true, false, "imap.qq.com", "imap.qq.com", ""),
                                new ConnectorCredentialField("email", "Email", "邮箱地址", "text", true, false, "name@qq.com", "", ""),
                                new ConnectorCredentialField("app_password", "Auth Code", "IMAP 授权码", "password", true, true, "输入 16 位授权码", "", "在邮箱设置 → POP3/IMAP 服务中生成")
                        ),
                        "https://wx.mail.qq.com", "https://service.mail.qq.com",
                        "使用授权码而非邮箱登录密码，安全可控", false,
                        List.of("mail", "imap")),

                // === 出行地图 (travel) ===
                new ConnectorCatalogEntry("amap", "AMap", "高德地图", "travel",
                        ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://mcp.amap.com/mcp", "地理编码、路径规划、周边 POI 与实时天气查询",
                        "amap", "#0284c7",
                        List.of(apiKeyField("输入高德 Web 服务 Key", "在高德开放平台申请 Web 服务 Key")),
                        "https://console.amap.com/dev/key/app", "https://lbs.amap.com/api/mcp-server/summary",
                        "原生支持官方 Streamable HTTP MCP 端点", true,
                        List.of("map", "route", "weather")),
                new ConnectorCatalogEntry("baidu-map", "Baidu Map", "百度地图", "travel",
                        ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://mcp.map.baidu.com/mcp", "驾车/公交路线、地点搜索与实时路况",
                        "baidu-map", "#3385ff",
                        List.of(apiKeyField("输入百度地图 AK", "在百度地图开放平台申请服务端 AK")),
                        "https://lbsyun.baidu.com/apiconsole/key", "https://lbsyun.baidu.com",
                        "为出差与外勤场景提供精准地理能力", true,
                        List.of("map", "poi")),

                // === 资讯搜索 (media) ===
                new ConnectorCatalogEntry("tavily", "Tavily Search", "Tavily AI 搜索", "media",
                        ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://mcp.tavily.com/mcp", "专为智能体优化的联网检索、摘要与新闻事实核验",
                        "tavily", "#0d9488",
                        List.of(apiKeyField("tvly-xxxx", "在 Tavily 控制台获取 API Key")),
                        "https://app.tavily.com", "https://docs.tavily.com",
                        "低噪声、结构化返回，直接注入 RAG 上下文", true,
                        List.of("search", "web", "mcp")),
                new ConnectorCatalogEntry("brave-search", "Brave Search", "Brave 联网搜索", "media",
                        ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://api.search.brave.com/res/v1", "高隐私网页与新闻搜索 API",
                        "brave-search", "#fb542b",
                        List.of(apiKeyField("BSAxxxx", "在 Brave Search API Portal 获取")),
                        "https://api.search.brave.com/app/keys", "https://api.search.brave.com/app/documentation",
                        "支持多语言技术资讯实时检索", true,
                        List.of("search", "news")),
                new ConnectorCatalogEntry("firecrawl", "Firecrawl", "Firecrawl 网页解析", "media",
                        ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "https://mcp.firecrawl.dev/mcp", "JS 动态渲染页面抓取、站点爬取与结构化提取",
                        "firecrawl", "#f97316",
                        List.of(apiKeyField("fc-xxxx", "在 Firecrawl 控制台获取 Key")),
                        "https://www.firecrawl.dev/app", "https://docs.firecrawl.dev",
                        "复杂单页应用也能提取为高纯度 Markdown", true,
                        List.of("crawl", "scrape", "markdown")),

                // === 自托管引擎 (self_hosted) ===
                new ConnectorCatalogEntry("dify", "Dify", "Dify 工作流", "self_hosted",
                        ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                        "", "将既有 Dify Workflow / Agent 应用作为 MCP 工具编排调用",
                        "dify", "#155eef",
                        List.of(
                                baseUrlField("", "https://dify.example.com/v1"),
                                apiKeyField("app-xxxx", "在 Dify 应用 → 访问 API 获取密钥")
                        ),
                        "", "https://docs.dify.ai",
                        "平滑复用团队已沉淀的 Dify 流程资产", false,
                        List.of("workflow", "ai", "self-hosted"))
        );
    }
}
