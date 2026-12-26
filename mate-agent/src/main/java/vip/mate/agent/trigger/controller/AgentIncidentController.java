package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.SreIncidentCommandService;
import vip.mate.agent.application.command.SreIncidentCommandService.AlertmanagerPayload;
import vip.mate.agent.domain.model.aggregate.SreIncidentAggregate;
import vip.mate.agent.types.enums.IncidentStatus;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/incidents")
@RequiredArgsConstructor
public class AgentIncidentController {

    private final SreIncidentCommandService incidentService;

    public record SimulateAlertRequest(String serviceName, String alertName, String severity, String summary) {}

    /**
     * Prometheus Alertmanager webhook endpoint — authenticated strictly via
     * {@code X-Alertmanager-Token} (or Bearer) shared secret.
     */
    @PostMapping("/webhook/alertmanager")
    public Result<List<SreIncidentAggregate>> webhook(
            @RequestBody AlertmanagerPayload payload,
            @RequestHeader(value = "X-Alertmanager-Token", required = false) String tokenHeader,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String token = (tokenHeader != null && !tokenHeader.isBlank()) ? tokenHeader : authHeader;
        return Result.ok(incidentService.ingestAlertmanagerWebhook(payload, token));
    }

    @GetMapping
    @SaCheckPermission("agent:governance:view")
    public Result<List<SreIncidentAggregate>> list(
            @RequestParam(required = false) IncidentStatus status,
            @RequestParam(defaultValue = "30") int limit) {
        return Result.ok(incidentService.listRecent(status, limit));
    }

    @PostMapping("/simulate")
    @SaCheckPermission("agent:governance:view")
    public Result<SreIncidentAggregate> simulate(@RequestBody(required = false) SimulateAlertRequest req) {
        if (req == null) {
            return Result.ok(incidentService.simulateAlert(null, null, null, null));
        }
        return Result.ok(incidentService.simulateAlert(
                req.serviceName(), req.alertName(), req.severity(), req.summary()));
    }

    @PostMapping("/{id}/handoff")
    @SaCheckPermission("agent:chat:view")
    public Result<SreIncidentAggregate> handoff(@PathVariable String id) {
        return Result.ok(incidentService.handoffToCodingTeam(id));
    }

    @PostMapping("/{id}/resolve")
    @SaCheckPermission("agent:governance:view")
    public Result<SreIncidentAggregate> resolve(@PathVariable String id) {
        return Result.ok(incidentService.resolveIncident(id));
    }
}
