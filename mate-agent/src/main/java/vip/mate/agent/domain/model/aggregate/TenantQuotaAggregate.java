package vip.mate.agent.domain.model.aggregate;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.model.entity.BaseEntity;

import java.time.LocalDate;

@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class TenantQuotaAggregate extends BaseEntity {

    public static final long DEFAULT_DAILY_TOKEN_LIMIT = 500_000L;
    public static final long DEFAULT_MONTHLY_TOKEN_LIMIT = 10_000_000L;
    public static final int DEFAULT_MAX_CONCURRENT_TASKS = 10;

    private String tenantId;
    private Long dailyTokenLimit;
    private Long monthlyTokenLimit;
    private Integer maxConcurrentTasks;
    private Long tokensUsedToday;
    private Long tokensUsedMonth;
    private Integer tasksCreatedToday;
    private String quotaDate;
    private String quotaMonth;

    public static TenantQuotaAggregate defaultFor(String id, String tenantId) {
        LocalDate today = LocalDate.now();
        return TenantQuotaAggregate.builder()
                .id(id)
                .tenantId(tenantId == null || tenantId.isBlank() ? "0" : tenantId)
                .dailyTokenLimit(DEFAULT_DAILY_TOKEN_LIMIT)
                .monthlyTokenLimit(DEFAULT_MONTHLY_TOKEN_LIMIT)
                .maxConcurrentTasks(DEFAULT_MAX_CONCURRENT_TASKS)
                .tokensUsedToday(0L)
                .tokensUsedMonth(0L)
                .tasksCreatedToday(0)
                .quotaDate(today.toString())
                .quotaMonth(today.toString().substring(0, 7))
                .build();
    }

    public void rolloverIfNeeded(LocalDate today) {
        String dateStr = today.toString();
        String monthStr = dateStr.substring(0, 7);
        if (!monthStr.equals(this.quotaMonth)) {
            this.quotaMonth = monthStr;
            this.tokensUsedMonth = 0L;
        }
        if (!dateStr.equals(this.quotaDate)) {
            this.quotaDate = dateStr;
            this.tokensUsedToday = 0L;
            this.tasksCreatedToday = 0;
        }
    }

    public void consumeTokens(int tokens, LocalDate today) {
        rolloverIfNeeded(today);
        int delta = Math.max(0, tokens);
        long nextDaily = (tokensUsedToday == null ? 0L : tokensUsedToday) + delta;
        long dailyLimit = dailyTokenLimit == null ? DEFAULT_DAILY_TOKEN_LIMIT : dailyTokenLimit;
        if (nextDaily > dailyLimit) {
            throw new BizException(AgentErrorCode.QUOTA_EXCEEDED.getCode(),
                    "Tenant daily token quota exceeded: " + nextDaily + "/" + dailyLimit);
        }
        long nextMonthly = (tokensUsedMonth == null ? 0L : tokensUsedMonth) + delta;
        long monthlyLimit = monthlyTokenLimit == null ? DEFAULT_MONTHLY_TOKEN_LIMIT : monthlyTokenLimit;
        if (nextMonthly > monthlyLimit) {
            throw new BizException(AgentErrorCode.QUOTA_EXCEEDED.getCode(),
                    "Tenant monthly token quota exceeded: " + nextMonthly + "/" + monthlyLimit);
        }
        this.tokensUsedToday = nextDaily;
        this.tokensUsedMonth = nextMonthly;
    }

    public void recordTaskCreated(LocalDate today) {
        rolloverIfNeeded(today);
        this.tasksCreatedToday = (tasksCreatedToday == null ? 0 : tasksCreatedToday) + 1;
    }

    public void updateLimits(long dailyLimit, long monthlyLimit, int maxConcurrent) {
        if (dailyLimit <= 0 || monthlyLimit <= 0 || maxConcurrent <= 0) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Quota limits must be positive");
        }
        if (monthlyLimit < dailyLimit) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "monthlyTokenLimit must be >= dailyTokenLimit");
        }
        this.dailyTokenLimit = dailyLimit;
        this.monthlyTokenLimit = monthlyLimit;
        this.maxConcurrentTasks = maxConcurrent;
    }
}
