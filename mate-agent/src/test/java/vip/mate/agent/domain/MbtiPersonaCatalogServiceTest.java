package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.service.MbtiPersonaCatalogService;
import vip.mate.base.exception.BizException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MbtiPersonaCatalogServiceTest {

    @Test
    void providesAll16PersonasAndEnrichesPrompts() {
        MbtiPersonaCatalogService svc = new MbtiPersonaCatalogService();
        assertThat(svc.listAll()).hasSize(16);
        assertThat(svc.validateOrNull("intj").code()).isEqualTo("INTJ");

        String enriched = svc.enrichSystemPrompt("Focus on DDD.", "INTJ");
        assertThat(enriched).contains("[MBTI INTJ").contains("Focus on DDD.");

        assertThatThrownBy(() -> svc.validateOrNull("XXXX")).isInstanceOf(BizException.class);
    }
}
