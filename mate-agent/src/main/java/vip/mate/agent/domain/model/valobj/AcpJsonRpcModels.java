package vip.mate.agent.domain.model.valobj;

import java.util.Map;

public final class AcpJsonRpcModels {
    private AcpJsonRpcModels() {}

    public record AcpJsonRpcRequest(String jsonrpc, Object id, String method, Map<String, Object> params) {}
    public record AcpJsonRpcError(int code, String message) {}
    public record AcpJsonRpcResponse(String jsonrpc, Object id, Object result, AcpJsonRpcError error) {
        public static AcpJsonRpcResponse ok(Object id, Object result) {
            return new AcpJsonRpcResponse("2.0", id, result, null);
        }
        public static AcpJsonRpcResponse fail(Object id, int code, String message) {
            return new AcpJsonRpcResponse("2.0", id, null, new AcpJsonRpcError(code, message));
        }
    }
}
