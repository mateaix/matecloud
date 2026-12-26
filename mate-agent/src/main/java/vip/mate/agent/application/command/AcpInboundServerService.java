package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IAcpSessionRepository;
import vip.mate.agent.domain.model.aggregate.AcpInboundSessionAggregate;
import vip.mate.agent.domain.model.valobj.AcpJsonRpcModels.AcpJsonRpcError;
import vip.mate.agent.domain.model.valobj.AcpJsonRpcModels.AcpJsonRpcRequest;
import vip.mate.agent.domain.model.valobj.AcpJsonRpcModels.AcpJsonRpcResponse;
import vip.mate.agent.domain.service.AcpProtocolDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.AcpSessionStatus;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AcpInboundServerService {

    private final IAcpSessionRepository repository;
    private final AcpProtocolDomainService protocolService;

    public List<AcpInboundSessionAggregate> listSessions() {
        return repository.findByTenant(AgentAuthContext.currentTenantId());
    }

    @Transactional(rollbackFor = Exception.class)
    public AcpJsonRpcResponse handle(AcpJsonRpcRequest req) {
        Optional<AcpJsonRpcError> err = protocolService.validate(req);
        if (err.isPresent()) {
            return AcpJsonRpcResponse.fail(req == null ? null : req.id(), err.get().code(), err.get().message());
        }
        Map<String, Object> params = req.params() == null ? Map.of() : req.params();
        return switch (req.method()) {
            case "initialize" -> AcpJsonRpcResponse.ok(req.id(), Map.of(
                    "protocolVersion", "1.0",
                    "serverName", "mate-agent-acp",
                    "capabilities", List.of("session/new", "session/prompt", "session/cancel", "tools/list")
            ));
            case "session/new" -> {
                AcpInboundSessionAggregate session = AcpInboundSessionAggregate.builder()
                        .id(SnowflakeUtil.newSnowflakeId())
                        .tenantId(AgentAuthContext.currentTenantId())
                        .clientName(String.valueOf(params.getOrDefault("clientName", "external-ide")))
                        .clientVersion(String.valueOf(params.getOrDefault("clientVersion", "1.0")))
                        .agentCode(String.valueOf(params.getOrDefault("agentCode", "dev-delivery-team")))
                        .protocolVersion("1.0")
                        .status(AcpSessionStatus.INITIALIZED)
                        .build();
                repository.save(session);
                yield AcpJsonRpcResponse.ok(req.id(), Map.of("sessionId", session.getId(), "agentCode", session.getAgentCode()));
            }
            case "session/prompt" -> {
                String sid = String.valueOf(params.get("sessionId"));
                Optional<AcpInboundSessionAggregate> opt = repository.findById(sid);
                if (opt.isEmpty() || !AgentAuthContext.currentTenantId().equals(opt.get().getTenantId())) {
                    yield AcpJsonRpcResponse.fail(req.id(), AcpProtocolDomainService.INVALID_PARAMS, "Session not found");
                }
                AcpInboundSessionAggregate s = opt.get();
                s.activate(s.getLinkedTaskId());
                repository.update(s);
                yield AcpJsonRpcResponse.ok(req.id(), Map.of(
                        "sessionId", s.getId(),
                        "agentCode", s.getAgentCode(),
                        "status", "ACCEPTED",
                        "promptEcho", String.valueOf(params.getOrDefault("prompt", ""))
                ));
            }
            case "session/cancel" -> {
                String sid = String.valueOf(params.get("sessionId"));
                Optional<AcpInboundSessionAggregate> opt = repository.findById(sid);
                if (opt.isEmpty() || !AgentAuthContext.currentTenantId().equals(opt.get().getTenantId())) {
                    yield AcpJsonRpcResponse.fail(req.id(), AcpProtocolDomainService.INVALID_PARAMS, "Session not found");
                }
                AcpInboundSessionAggregate s = opt.get();
                s.close();
                repository.update(s);
                yield AcpJsonRpcResponse.ok(req.id(), Map.of("sessionId", s.getId(), "status", "CLOSED"));
            }
            case "tools/list" -> AcpJsonRpcResponse.ok(req.id(), Map.of(
                    "endpoint", "/api/v1/agent/tools",
                    "protocol", "ACP-JSON-RPC-2.0"
            ));
            default -> AcpJsonRpcResponse.fail(req.id(), AcpProtocolDomainService.METHOD_NOT_FOUND, "Unsupported method");
        };
    }
}
