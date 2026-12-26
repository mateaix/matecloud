package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.service.CronScheduleDomainService;
import vip.mate.base.exception.BizException;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CronScheduleDomainServiceTest {

    private final CronScheduleDomainService cron = new CronScheduleDomainService();

    @Test
    void computesDeterministicNextFireTimes() {
        LocalDateTime base = LocalDateTime.of(2026, 12, 26, 8, 30);
        assertThat(cron.nextFireTime("0 9 * * *", base))
                .isEqualTo(LocalDateTime.of(2026, 12, 26, 9, 0));
        assertThat(cron.nextFireTime("*/15 * * * *", base))
                .isEqualTo(LocalDateTime.of(2026, 12, 26, 8, 45));
        assertThat(cron.nextFireTime("30 8 * * *", base))
                .isEqualTo(LocalDateTime.of(2026, 12, 27, 8, 30));
    }

    @Test
    void rejectsInvalidCronExpressions() {
        assertThatThrownBy(() -> cron.validateCron("0 9 * *")).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> cron.validateCron("60 9 * * *")).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> cron.validateCron("0 25 * * *")).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> cron.validateCron("*/0 * * * *")).isInstanceOf(BizException.class);
    }
}
