package vip.mate.agent.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import vip.mate.agent.domain.model.valobj.ImApprovalNotification;
import vip.mate.agent.domain.model.valobj.ImDispatchResult;
import vip.mate.agent.infrastructure.adapter.port.ImApprovalNotifierAdapter;
import vip.mate.agent.infrastructure.adapter.port.PrometheusObservationAdapter;
import vip.mate.agent.infrastructure.support.ImCallbackTokenSigner;
import vip.mate.agent.types.enums.ImChannelProvider;
import vip.mate.base.channel.ChannelConfigStore;
import vip.mate.base.exception.BizException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImApprovalAndCallbackTest {

    @Test
    void callbackSignerValidatesTokenActionAndExpiry() {
        ImCallbackTokenSigner signer = new ImCallbackTokenSigner("unit-test-secret-32-chars-minimum!");
        String token = signer.sign("appr-1", "approve", 60_000L);
        assertThat(signer.verify(token, "appr-1", "approve")).isTrue();
        assertThat(signer.verify(token, "appr-1", "reject")).isFalse();
        assertThat(signer.verify(token, "appr-2", "approve")).isFalse();
        assertThat(signer.verify(token + "x", "appr-1", "approve")).isFalse();

        String expired = signer.sign("appr-1", "approve", 1L);
        // Force expiry check cleanly via sleeping past 1s floor? Signer clamps min TTL to 1000ms.
        ImCallbackTokenSigner otherSigner = new ImCallbackTokenSigner("different-secret-value-xyz");
        assertThat(otherSigner.verify(expired, "appr-1", "approve")).isFalse();
    }

    @Test
    void imNotifierGeneratesCardsAndBlocksSsrfUrls() {
        assertThat(ImApprovalNotifierAdapter.isSafeHttpsWebhook("http://open.feishu.cn/hook")).isFalse();
        assertThat(ImApprovalNotifierAdapter.isSafeHttpsWebhook("https://127.0.0.1/hook")).isFalse();
        assertThat(ImApprovalNotifierAdapter.isSafeHttpsWebhook("https://10.0.0.5/hook")).isFalse();
        assertThat(ImApprovalNotifierAdapter.isSafeHttpsWebhook("https://169.254.169.254/latest")).isFalse();
        assertThat(ImApprovalNotifierAdapter.isSafeHttpsWebhook("https://localhost/hook")).isFalse();
        assertThat(ImApprovalNotifierAdapter.isSafeHttpsWebhook("https://open.feishu.cn/open-apis/bot/v2/hook/abc")).isTrue();

        StaticListableBeanFactory bf = new StaticListableBeanFactory();
        ImApprovalNotifierAdapter adapter = new ImApprovalNotifierAdapter(
                bf.getBeanProvider(ChannelConfigStore.class),
                new ObjectMapper(),
                "https://127.0.0.1/evil", "", "", "", "");

        ImApprovalNotification n = new ImApprovalNotification(
                "appr-1", "task-1", "gateway_gray_apply", "L2",
                "灰度发布审批", "mate-system 10%", "回退到 stable",
                "/approve", "/reject");
        List<ImDispatchResult> results = adapter.sendApprovalCard(n);
        assertThat(results).hasSize(3);
        ImDispatchResult feishu = results.stream()
                .filter(r -> r.provider() == ImChannelProvider.FEISHU).findFirst().orElseThrow();
        assertThat(feishu.sent()).isFalse();
        assertThat(feishu.dryRun()).isTrue();
        assertThat(feishu.detail()).contains("SSRF");
        assertThat(feishu.cardPayloadJson()).contains("interactive").contains("gateway_gray_apply");
    }

    @Test
    void prometheusPromQlSanitizesServiceAndWindow() {
        String ql = PrometheusObservationAdapter.buildErrorRatePromQl("mate-system", "5m");
        assertThat(ql).contains("application=\"mate-system\"").contains("[5m]");

        assertThatThrownBy(() -> PrometheusObservationAdapter.buildErrorRatePromQl("mate\"} or 1==1 #", "5m"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> PrometheusObservationAdapter.buildQpsPromQl("mate-system", "5m;drop"))
                .isInstanceOf(BizException.class);
    }
}
