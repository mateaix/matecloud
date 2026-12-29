package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaIgnore;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.ConnectorCommandService;
import vip.mate.agent.application.command.ConnectorCommandService.ConnectorInstanceView;
import vip.mate.agent.application.command.ConnectorCommandService.CreateConnectorCommand;
import vip.mate.agent.application.command.ConnectorCommandService.CustomMcpSaveCommand;
import vip.mate.agent.application.command.ConnectorCommandService.DraftTestCommand;
import vip.mate.agent.application.command.ConnectorCommandService.UpdateConnectorCommand;
import vip.mate.agent.application.command.ConnectorCommandService.VisibilityUpdateCommand;
import vip.mate.agent.application.command.ConnectorOAuthService;
import vip.mate.agent.application.command.ConnectorOAuthService.ConnectorOAuthInfo;
import vip.mate.agent.application.command.ConnectorOAuthService.OAuthDiscoveryResult;
import vip.mate.agent.application.command.ConnectorOAuthService.OAuthStartRequest;
import vip.mate.agent.application.command.ConnectorOAuthService.OAuthStartResult;
import vip.mate.agent.application.command.ConnectorRuntimeService;
import vip.mate.agent.domain.model.aggregate.SecurityAuditAggregate;
import vip.mate.agent.domain.model.valobj.ConnectorCatalogEntry;
import vip.mate.agent.domain.model.valobj.ConnectorCategorySummary;
import vip.mate.agent.domain.model.valobj.ConnectorHealthEntry;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorPromptDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorPromptResult;
import vip.mate.agent.domain.model.valobj.ConnectorResourceContent;
import vip.mate.agent.domain.model.valobj.ConnectorResourceDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.base.result.Result;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/agent/connectors")
@RequiredArgsConstructor
public class AgentConnectorController {

    private final ConnectorCommandService service;
    private final ConnectorRuntimeService runtimeService;
    private final ConnectorOAuthService oauthService;

    @GetMapping("/catalog")
    @SaCheckPermission("agent:expert:list")
    public Result<List<ConnectorCatalogEntry>> catalog(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String q) {
        if ((category == null || category.isBlank()) && (q == null || q.isBlank())) {
            return Result.ok(service.listCatalog());
        }
        return Result.ok(service.searchCatalog(category, q));
    }

    @GetMapping("/categories")
    @SaCheckPermission("agent:expert:list")
    public Result<List<ConnectorCategorySummary>> categories() {
        return Result.ok(service.listCategories());
    }

    @GetMapping
    @SaCheckPermission("agent:expert:list")
    public Result<List<ConnectorInstanceView>> list() {
        return Result.ok(service.listInstances());
    }

    @PostMapping
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorInstanceView> create(@RequestBody CreateConnectorCommand cmd) {
        return Result.ok(service.create(cmd));
    }

    @PutMapping("/{id}")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorInstanceView> update(@PathVariable String id, @RequestBody UpdateConnectorCommand cmd) {
        return Result.ok(service.update(id, cmd));
    }

    @PutMapping("/{id}/enabled")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorInstanceView> toggle(@PathVariable String id, @RequestParam boolean enabled) {
        return Result.ok(service.toggle(id, enabled));
    }

    @PatchMapping("/{id}/default-open")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorInstanceView> defaultOpen(@PathVariable String id, @RequestParam boolean defaultOpen) {
        return Result.ok(service.updateDefaultOpen(id, defaultOpen));
    }

    @PatchMapping("/{id}/visibility")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorInstanceView> visibility(@PathVariable String id, @RequestBody VisibilityUpdateCommand cmd) {
        return Result.ok(service.updateVisibility(id, cmd));
    }

    @PatchMapping("/{id}/allowed-tools")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorInstanceView> allowedTools(@PathVariable String id, @RequestBody List<String> allowedTools) {
        return Result.ok(service.updateAllowedTools(id, allowedTools));
    }

    @PostMapping("/{id}/probe")
    @SaCheckPermission("agent:expert:list")
    public Result<ConnectorProbeResult> probe(@PathVariable String id) {
        return Result.ok(runtimeService.probeAndSyncCache(id));
    }

    @GetMapping("/{id}/tools")
    @SaCheckPermission("agent:expert:list")
    public Result<List<ConnectorToolDescriptor>> tools(
            @PathVariable String id,
            @RequestParam(defaultValue = "false") boolean refresh) {
        return Result.ok(runtimeService.listTools(id, refresh));
    }

    @PostMapping("/{id}/tools/{toolName}/invoke")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorToolInvokeResult> invokeTool(
            @PathVariable String id,
            @PathVariable String toolName,
            @RequestBody(required = false) Map<String, Object> arguments) {
        return Result.ok(runtimeService.invokeTool(id, toolName, arguments));
    }

    @GetMapping("/health")
    @SaCheckPermission("agent:expert:list")
    public Result<List<ConnectorHealthEntry>> health() {
        return Result.ok(runtimeService.healthSnapshot());
    }

    @PostMapping("/health/reset")
    @SaCheckPermission("agent:expert:edit")
    public Result<Void> resetHealth(@RequestParam(required = false) String connectorId) {
        runtimeService.resetHealth(connectorId);
        return Result.ok();
    }

    // === MCP Resources, Prompts & Audit ===

    @GetMapping("/{id}/resources")
    @SaCheckPermission("agent:expert:list")
    public Result<List<ConnectorResourceDescriptor>> resources(@PathVariable String id) {
        return Result.ok(runtimeService.listResources(id));
    }

    @PostMapping("/{id}/resources/read")
    @SaCheckPermission("agent:expert:list")
    public Result<ConnectorResourceContent> readResource(@PathVariable String id,
                                                         @RequestBody Map<String, String> body) {
        return Result.ok(runtimeService.readResource(id, body == null ? "" : body.getOrDefault("uri", "")));
    }

    @GetMapping("/{id}/prompts")
    @SaCheckPermission("agent:expert:list")
    public Result<List<ConnectorPromptDescriptor>> prompts(@PathVariable String id) {
        return Result.ok(runtimeService.listPrompts(id));
    }

    @PostMapping("/{id}/prompts/{name}/render")
    @SaCheckPermission("agent:expert:list")
    public Result<ConnectorPromptResult> renderPrompt(@PathVariable String id,
                                                      @PathVariable String name,
                                                      @RequestBody(required = false) Map<String, Object> arguments) {
        return Result.ok(runtimeService.getPrompt(id, name, arguments));
    }

    @GetMapping("/audit-logs")
    @SaCheckPermission("agent:expert:list")
    public Result<List<SecurityAuditAggregate>> auditLogs(@RequestParam(defaultValue = "50") int limit) {
        return Result.ok(runtimeService.listAuditLogs(limit));
    }

    // === OAuth2 PKCE Lifecycle ===

    @GetMapping("/{id}/auth-info")
    @SaCheckPermission("agent:expert:list")
    public Result<ConnectorOAuthInfo> authInfo(@PathVariable String id) {
        return Result.ok(oauthService.getAuthInfo(id));
    }

    @PostMapping("/{id}/oauth/start")
    @SaCheckPermission("agent:expert:edit")
    public Result<OAuthStartResult> startOAuth(@PathVariable String id, @RequestBody OAuthStartRequest req) {
        return Result.ok(oauthService.startOAuth(id, req));
    }

    @PostMapping("/oauth/discover")
    @SaCheckPermission("agent:expert:edit")
    public Result<OAuthDiscoveryResult> discoverOAuth(@RequestBody Map<String, String> body) {
        return Result.ok(oauthService.discoverMetadata(body == null ? "" : body.getOrDefault("endpointUrl", "")));
    }

    @GetMapping("/oauth/callback")
    @SaIgnore
    public Object oauthCallback(@RequestParam String state,
                                @RequestParam String code,
                                @RequestParam(defaultValue = "json") String format) {
        if ("html".equalsIgnoreCase(format)) {
            try {
                ConnectorOAuthInfo info = oauthService.handleCallback(state, code);
                return org.springframework.http.ResponseEntity.ok()
                        .header("Content-Type", "text/html; charset=UTF-8")
                        .body(oauthService.buildCallbackPopupHtml(true, info.connectorId(), "授权已完成"));
            } catch (Exception e) {
                return org.springframework.http.ResponseEntity.badRequest()
                        .header("Content-Type", "text/html; charset=UTF-8")
                        .body(oauthService.buildCallbackPopupHtml(false, "", e.getMessage()));
            }
        }
        return Result.ok(oauthService.handleCallback(state, code));
    }

    @PostMapping("/{id}/oauth/refresh")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorOAuthInfo> refreshOAuth(@PathVariable String id) {
        return Result.ok(oauthService.refreshToken(id));
    }

    @PostMapping("/test-draft")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorProbeResult> testDraft(@RequestBody DraftTestCommand cmd) {
        return Result.ok(service.testDraft(cmd));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:expert:edit")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok();
    }

    // === Custom MCP Server Endpoints ===

    @GetMapping("/custom-mcp")
    @SaCheckPermission("agent:expert:list")
    public Result<List<ConnectorInstanceView>> listCustomMcps() {
        return Result.ok(service.listCustomMcps());
    }

    @PostMapping("/custom-mcp")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorInstanceView> createCustomMcp(@RequestBody CustomMcpSaveCommand cmd) {
        return Result.ok(service.createCustomMcp(cmd));
    }

    @PutMapping("/custom-mcp/{id}")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorInstanceView> updateCustomMcp(@PathVariable String id, @RequestBody CustomMcpSaveCommand cmd) {
        return Result.ok(service.updateCustomMcp(id, cmd));
    }

    @PatchMapping("/custom-mcp/{id}")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorInstanceView> patchCustomMcp(@PathVariable String id, @RequestBody Map<String, Object> patch) {
        return Result.ok(service.patchCustomMcp(id, patch));
    }

    @PostMapping("/custom-mcp/test")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorProbeResult> testCustomMcp(@RequestBody DraftTestCommand cmd) {
        DraftTestCommand normalized = new DraftTestCommand(
                cmd.connectorId(), "custom-mcp", cmd.name(), cmd.authKind(),
                cmd.mcpMode() != null ? cmd.mcpMode()
                        : (cmd.transportType() == vip.mate.agent.types.enums.ConnectorTransportType.STDIO
                        ? ConnectorMcpMode.STDIO : ConnectorMcpMode.REMOTE),
                cmd.transportType(), cmd.endpointUrl(), cmd.rawCredentials(), cmd.credentials(),
                cmd.headers(), cmd.command(), cmd.args(), cmd.env(), cmd.timeoutMs()
        );
        return Result.ok(service.testDraft(normalized));
    }

    @DeleteMapping("/custom-mcp/{id}")
    @SaCheckPermission("agent:expert:edit")
    public Result<Void> deleteCustomMcp(@PathVariable String id) {
        service.delete(id);
        return Result.ok();
    }
}
