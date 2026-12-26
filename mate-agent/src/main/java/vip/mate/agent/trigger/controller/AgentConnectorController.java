package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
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
import vip.mate.agent.domain.model.valobj.ConnectorCatalogEntry;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/connectors")
@RequiredArgsConstructor
public class AgentConnectorController {

    private final ConnectorCommandService service;

    @GetMapping("/catalog")
    @SaCheckPermission("agent:expert:list")
    public Result<List<ConnectorCatalogEntry>> catalog() {
        return Result.ok(service.listCatalog());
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

    @PutMapping("/{id}/enabled")
    @SaCheckPermission("agent:expert:edit")
    public Result<ConnectorInstanceView> toggle(@PathVariable String id, @RequestParam boolean enabled) {
        return Result.ok(service.toggle(id, enabled));
    }

    @PostMapping("/{id}/probe")
    @SaCheckPermission("agent:expert:list")
    public Result<ConnectorProbeResult> probe(@PathVariable String id) {
        return Result.ok(service.probe(id));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:expert:edit")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok();
    }
}
