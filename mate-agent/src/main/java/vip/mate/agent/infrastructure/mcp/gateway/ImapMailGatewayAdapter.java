package vip.mate.agent.infrastructure.mcp.gateway;

import org.springframework.stereotype.Component;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lightweight zero-dependency IMAPS (TLS 993) gateway adapter for mailbox health probe
 * and safe credential verification.
 */
@Component
public class ImapMailGatewayAdapter implements ConnectorGatewayAdapter {

    private final ConnectorSecurityPolicyService securityPolicy;

    public ImapMailGatewayAdapter(ConnectorSecurityPolicyService securityPolicy) {
        this.securityPolicy = securityPolicy;
    }

    @Override
    public Set<String> supportedKinds() {
        return Set.of("qq-mail");
    }

    @Override
    public List<ConnectorToolDescriptor> listTools(ConnectorSpec spec) {
        return List.of(new ConnectorToolDescriptor("check_mailbox", "检测邮箱连通性", "通过 IMAPS TLS 握手校验邮箱授权码有效性",
                "{\"type\":\"object\",\"properties\":{}}", true, false, "L0"));
    }

    @Override
    public ConnectorProbeResult probe(ConnectorSpec spec) {
        long start = System.currentTimeMillis();
        ConnectorToolInvokeResult res = invoke(spec, "check_mailbox", Map.of());
        List<ConnectorToolDescriptor> tools = listTools(spec);
        return new ConnectorProbeResult(spec.connectorId(), res.success(), res.success() ? "READY" : "ERROR",
                res.output(), System.currentTimeMillis() - start, res.success() ? tools.size() : 0,
                res.success() ? tools : List.of(), res.errorCode(), 0,
                "AUTH_ERROR".equals(res.errorCode()) ? "EXPIRED" : "OK");
    }

    @Override
    public ConnectorToolInvokeResult invoke(ConnectorSpec spec, String toolName, Map<String, Object> args) {
        long start = System.currentTimeMillis();
        String host = spec.credentials().getOrDefault("imap_host", "imap.qq.com").trim();
        String email = spec.credentials().getOrDefault("email", "").trim();
        String pass = spec.credentials().getOrDefault("app_password", "").trim();
        if (host.isBlank() || email.isBlank() || pass.isBlank()) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    "请填写 imap_host、email 与 IMAP 授权码", true, false, 0L, "MISSING_CREDS");
        }
        if (securityPolicy.isBlockedHost(host.toLowerCase(), false)) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    "SSRF 拦截：禁止连接内网 IMAP 主机 " + host, true, false, 0L, "POLICY_DENIED");
        }
        var dnsCheck = securityPolicy.validateResolvedAddresses("https://" + host, false);
        if (!dnsCheck.valid()) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    "DNS 重绑定拦截：" + dnsCheck.reason(), true, false, 0L, "POLICY_DENIED");
        }
        try (SSLSocket socket = (SSLSocket) SSLSocketFactory.getDefault().createSocket(host, 993)) {
            socket.setSoTimeout(6000);
            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            String greeting = reader.readLine();
            String safeEmail = email.replace("\"", "").replace("\r", "").replace("\n", "");
            String safePass = pass.replace("\"", "").replace("\r", "").replace("\n", "");
            writer.print("a1 LOGIN \"" + safeEmail + "\" \"" + safePass + "\"\r\n");
            writer.flush();
            String line;
            boolean ok = false;
            String detail = greeting == null ? "" : greeting;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("a1 ")) {
                    ok = line.startsWith("a1 OK");
                    detail = line;
                    break;
                }
            }
            writer.print("a2 LOGOUT\r\n");
            writer.flush();
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, ok,
                    ok ? "IMAPS 登录校验成功 (" + host + ")" : "IMAPS 鉴权失败: " + detail,
                    !ok, false, System.currentTimeMillis() - start, ok ? "" : "AUTH_ERROR");
        } catch (Exception e) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    "IMAPS 连接失败: " + e.getMessage(), true, false, System.currentTimeMillis() - start, "IMAP_FAILED");
        }
    }
}
