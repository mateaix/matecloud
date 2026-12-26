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
import vip.mate.agent.application.command.ImInboundGatewayCommandService;
import vip.mate.agent.domain.model.aggregate.ImInboundMessageAggregate;
import vip.mate.agent.domain.model.valobj.ImInboundEnvelope;
import vip.mate.agent.types.enums.ImInboundChannel;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/im/inbound")
@RequiredArgsConstructor
public class AgentImInboundController {

    private final ImInboundGatewayCommandService service;

    @GetMapping
    @SaCheckPermission("agent:governance:view")
    public Result<List<ImInboundMessageAggregate>> list(@RequestParam(defaultValue = "30") int limit) {
        return Result.ok(service.list(limit));
    }

    @PostMapping("/webhook/{channel}")
    public Result<ImInboundMessageAggregate> webhook(@PathVariable ImInboundChannel channel,
                                                     @RequestHeader(value = "X-Webhook-Token", required = false) String token,
                                                     @RequestBody ImInboundEnvelope envelope) {
        return Result.ok(service.ingestFromWebhook(channel, token, envelope));
    }

    @PostMapping("/simulate")
    @SaCheckPermission("agent:governance:view")
    public Result<ImInboundMessageAggregate> simulate(@RequestBody ImInboundEnvelope envelope) {
        ImInboundChannel ch = envelope.channel() == null ? ImInboundChannel.FEISHU : envelope.channel();
        return Result.ok(service.simulate(ch, envelope));
    }
}
