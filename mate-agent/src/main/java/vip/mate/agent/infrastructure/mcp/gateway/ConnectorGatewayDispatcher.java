package vip.mate.agent.infrastructure.mcp.gateway;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;
import vip.mate.agent.domain.model.valobj.DlpRedactionResult;
import vip.mate.agent.domain.service.DlpRedactionDomainService;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry and dispatcher routing GATEWAY-mode connectors to their protocol adapter,
 * applying unified DLP redaction and output length capping.
 */
@Slf4j
@Component
public class ConnectorGatewayDispatcher {

    private static final int MAX_OUTPUT_CHARS = 64_000;

    private final Map<String, ConnectorGatewayAdapter> byKind = new ConcurrentHashMap<>();
    private final DlpRedactionDomainService dlpService = new DlpRedactionDomainService();

    public ConnectorGatewayDispatcher(List<ConnectorGatewayAdapter> adapters) {
        if (adapters != null) {
            for (ConnectorGatewayAdapter adapter : adapters) {
                for (String kind : adapter.supportedKinds()) {
                    if (kind != null && !kind.isBlank()) {
                        byKind.put(kind.trim().toLowerCase(Locale.ROOT), adapter);
                    }
                }
            }
        }
        log.info("[mate-agent-gateway] registered {} protocol gateway kinds: {}", byKind.size(), byKind.keySet());
    }

    public boolean supports(String kind) {
        return kind != null && byKind.containsKey(kind.trim().toLowerCase(Locale.ROOT));
    }

    public Optional<ConnectorGatewayAdapter> findAdapter(String kind) {
        if (kind == null || kind.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(byKind.get(kind.trim().toLowerCase(Locale.ROOT)));
    }

    public List<ConnectorToolDescriptor> listTools(ConnectorSpec spec) {
        return findAdapter(spec.kind())
                .map(a -> a.listTools(spec))
                .orElse(List.of());
    }

    public ConnectorProbeResult probe(ConnectorSpec spec) {
        ConnectorGatewayAdapter adapter = findAdapter(spec.kind()).orElse(null);
        if (adapter == null) {
            return new ConnectorProbeResult(spec.connectorId(), false, "ERROR",
                    "未找到连接器 [" + spec.kind() + "] 的网关协议适配器", 0L, 0, List.of(),
                    "NO_GATEWAY_ADAPTER", 0, "OK");
        }
        ConnectorProbeResult raw = adapter.probe(spec);
        String safeDetail = dlpService.redact(raw.detail() == null ? "" : raw.detail()).redactedText();
        return new ConnectorProbeResult(
                raw.id(), raw.reachable(), raw.status(), safeDetail,
                raw.latencyMs(), raw.toolCount(), raw.tools(),
                raw.errorCode(), raw.httpStatus(), raw.authStatus()
        );
    }

    public ConnectorToolInvokeResult invoke(ConnectorSpec spec, String toolName, Map<String, Object> arguments) {
        ConnectorGatewayAdapter adapter = findAdapter(spec.kind()).orElse(null);
        if (adapter == null) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    "未找到连接器 [" + spec.kind() + "] 的网关协议适配器", true, false, 0L, "NO_GATEWAY_ADAPTER");
        }
        ConnectorToolInvokeResult raw = adapter.invoke(spec, toolName, arguments == null ? Map.of() : arguments);
        String text = raw.output() == null ? "" : raw.output();
        if (text.length() > MAX_OUTPUT_CHARS) {
            text = text.substring(0, MAX_OUTPUT_CHARS) + "\n...[OUTPUT_TRUNCATED]";
        }
        DlpRedactionResult dlp = dlpService.redact(text);
        return new ConnectorToolInvokeResult(
                raw.connectorId(), raw.toolName(), raw.success(),
                dlp.redactedText(), raw.error(), dlp.hitCount() > 0 || raw.redacted(),
                raw.latencyMs(), raw.errorCode()
        );
    }
}
