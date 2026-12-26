package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.valobj.AcpJsonRpcModels.AcpJsonRpcRequest;
import vip.mate.agent.domain.service.AcpProtocolDomainService;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AcpProtocolDomainServiceTest {

    private final AcpProtocolDomainService service = new AcpProtocolDomainService();

    @Test
    void validatesJsonRpcVersionMethodsAndRequiredParams() {
        assertTrue(service.validate(new AcpJsonRpcRequest("2.0", 1, "initialize", Map.of())).isEmpty());
        assertEquals(AcpProtocolDomainService.INVALID_REQUEST,
                service.validate(new AcpJsonRpcRequest("1.0", 1, "initialize", Map.of())).orElseThrow().code());
        assertEquals(AcpProtocolDomainService.METHOD_NOT_FOUND,
                service.validate(new AcpJsonRpcRequest("2.0", 1, "shell/exec", Map.of())).orElseThrow().code());
        assertEquals(AcpProtocolDomainService.INVALID_PARAMS,
                service.validate(new AcpJsonRpcRequest("2.0", 1, "session/prompt", Map.of())).orElseThrow().code());
    }
}
