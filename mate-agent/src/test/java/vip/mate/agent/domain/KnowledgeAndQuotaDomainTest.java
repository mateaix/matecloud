package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.aggregate.TenantQuotaAggregate;
import vip.mate.agent.domain.model.entity.KnowledgeDocEntity;
import vip.mate.agent.domain.model.valobj.KnowledgeSearchHit;
import vip.mate.agent.domain.service.KnowledgeSearchDomainService;
import vip.mate.base.exception.BizException;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KnowledgeAndQuotaDomainTest {

    @Test
    void knowledgeSearchRanksCjkAndEnglishQueries() {
        KnowledgeSearchDomainService search = new KnowledgeSearchDomainService();
        List<KnowledgeDocEntity> docs = List.of(
                KnowledgeDocEntity.builder().id("d1").title("网关灰度发布与回滚手册").category("runbook")
                        .tags("gateway,gray,灰度,回滚").content("金丝雀 5xx 超过阈值后自动回滚").enabled(1).build(),
                KnowledgeDocEntity.builder().id("d2").title("Flyway 数据库迁移排查").category("runbook")
                        .tags("mysql,flyway").content("deleteBatchIds 改为 deleteByIds").enabled(1).build()
        );
        List<KnowledgeSearchHit> cjkHits = search.search(docs, "灰度回滚", 5);
        assertThat(cjkHits).isNotEmpty();
        assertThat(cjkHits.get(0).docId()).isEqualTo("d1");

        List<KnowledgeSearchHit> enHits = search.search(docs, "Flyway", 5);
        assertThat(enHits).isNotEmpty();
        assertThat(enHits.get(0).docId()).isEqualTo("d2");
    }

    @Test
    void tenantQuotaEnforcesLimitsAndRollsOver() {
        TenantQuotaAggregate quota = TenantQuotaAggregate.defaultFor("q1", "t1");
        quota.updateLimits(1000L, 5000L, 4);
        LocalDate day1 = LocalDate.of(2026, 12, 26);

        quota.consumeTokens(600, day1);
        assertThat(quota.getTokensUsedToday()).isEqualTo(600L);
        assertThatThrownBy(() -> quota.consumeTokens(500, day1))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("daily token quota exceeded");

        // Next day resets daily counter while keeping monthly total.
        LocalDate day2 = LocalDate.of(2026, 12, 27);
        quota.consumeTokens(700, day2);
        assertThat(quota.getTokensUsedToday()).isEqualTo(700L);
        assertThat(quota.getTokensUsedMonth()).isEqualTo(1300L);

        // Next month resets both counters.
        LocalDate nextMonth = LocalDate.of(2027, 1, 2);
        quota.consumeTokens(100, nextMonth);
        assertThat(quota.getTokensUsedToday()).isEqualTo(100L);
        assertThat(quota.getTokensUsedMonth()).isEqualTo(100L);

        assertThatThrownBy(() -> quota.updateLimits(1000L, 500L, 4))
                .isInstanceOf(BizException.class);
    }
}
