package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.valobj.OffloadedPayload;
import vip.mate.agent.domain.service.PayloadOffloadDomainService;

import static org.assertj.core.api.Assertions.assertThat;

class PayloadOffloadDomainServiceTest {

    private final PayloadOffloadDomainService service = new PayloadOffloadDomainService(4000);

    @Test
    void smallPayloadPassesThroughUnchanged() {
        String payload = "{\"ok\":true,\"summary\":\"ok\",\"data\":{\"x\":1}}";
        OffloadedPayload result = service.offload("metric_query", payload);
        assertThat(result.offloaded()).isFalse();
        assertThat(result.artifactJson()).isNull();
        assertThat(result.contentSummary()).isEqualTo(payload);
    }

    @Test
    void largeJsonDataIsOffloadedToArtifact() {
        String big = "x".repeat(5000);
        String payload = "{\"ok\":true,\"summary\":\"25 logs\",\"data\":{\"logs\":\"" + big + "\"}}";
        OffloadedPayload result = service.offload("log_trace_search", payload);
        assertThat(result.offloaded()).isTrue();
        assertThat(result.contentSummary()).contains("\"data_ref\":\"artifact\"");
        assertThat(result.contentSummary()).doesNotContain(big);
        assertThat(result.contentSummary().length()).isLessThan(300);
        assertThat(result.artifactJson()).contains(big);
    }

    @Test
    void payloadWithFileUriIsNotOffloaded() {
        String big = "file:///tmp/report.pdf " + "x".repeat(5000);
        String payload = "{\"ok\":true,\"data\":\"" + big + "\"}";
        OffloadedPayload result = service.offload("log_trace_search", payload);
        assertThat(result.offloaded()).isFalse();
        assertThat(result.artifactJson()).isNull();
    }

    @Test
    void toolNameWithDollarAndBackslashDoesNotCrash() {
        String big = "y".repeat(5000);
        String payload = "{\"ok\":true,\"summary\":\"ok\",\"data\":\"" + big + "\"}";
        OffloadedPayload result = service.offload("$echo\\test", payload);
        assertThat(result.offloaded()).isTrue();
        assertThat(result.contentSummary()).contains("\"offloaded_tool\":\"$echo\\\\test\"");
        assertThat(result.contentSummary()).contains("\"data_ref\":\"artifact\"");
        assertThat(result.artifactJson()).isEqualTo("\"" + big + "\"");
    }
}
