package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IScheduledTaskRepository;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.ScheduledAgentTaskAggregate;
import vip.mate.agent.domain.service.CronScheduleDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.ScheduleStatus;
import vip.mate.agent.types.enums.TaskMode;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScheduledTaskCommandService {

    private final IScheduledTaskRepository scheduleRepository;
    private final CronScheduleDomainService cronService;
    private final AgentTaskCommandService taskCommandService;

    public record CreateScheduleCommand(
            String name,
            String agentCode,
            String cronExpression,
            String prompt,
            String deliveryChannel
    ) {}

    public List<ScheduledAgentTaskAggregate> list() {
        return scheduleRepository.findByTenant(AgentAuthContext.currentTenantId());
    }

    @Transactional(rollbackFor = Exception.class)
    public ScheduledAgentTaskAggregate create(CreateScheduleCommand cmd) {
        LocalDateTime nextRun = cronService.nextFireTime(cmd.cronExpression(), LocalDateTime.now());
        ScheduledAgentTaskAggregate agg = ScheduledAgentTaskAggregate.create(
                SnowflakeUtil.newSnowflakeId(), AgentAuthContext.currentTenantId(),
                cmd.name(), cmd.agentCode(), cmd.cronExpression(), cmd.prompt(),
                cmd.deliveryChannel(), nextRun);
        scheduleRepository.save(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public ScheduledAgentTaskAggregate toggle(String id, boolean active) {
        ScheduledAgentTaskAggregate agg = mustOwn(id);
        if (active) {
            agg.resume(cronService.nextFireTime(agg.getCronExpression(), LocalDateTime.now()));
        } else {
            agg.pause();
        }
        scheduleRepository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public ScheduledAgentTaskAggregate triggerNow(String id) {
        ScheduledAgentTaskAggregate agg = mustOwn(id);
        return executeSchedule(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public int pollAndRunDue() {
        LocalDateTime now = LocalDateTime.now();
        List<ScheduledAgentTaskAggregate> due = scheduleRepository.findDueActive(now);
        int count = 0;
        for (ScheduledAgentTaskAggregate agg : due) {
            try {
                executeSchedule(agg);
                count++;
            } catch (Exception e) {
                log.warn("[mate-agent-schedule] failed executing {}: {}", agg.getId(), e.getMessage());
                agg.recordExecution(null, "FAILED", cronService.nextFireTime(agg.getCronExpression(), now));
                scheduleRepository.update(agg);
            }
        }
        return count;
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        mustOwn(id);
        scheduleRepository.deleteById(id);
    }

    private ScheduledAgentTaskAggregate executeSchedule(ScheduledAgentTaskAggregate agg) {
        AgentTaskAggregate task = taskCommandService.createTask(
                new AgentTaskCommandService.CreateTaskCommand(
                        agg.getAgentCode(),
                        "[定时] " + agg.getName(),
                        agg.getPrompt(),
                        TaskMode.AUTO,
                        HitlPolicy.AUTO
                ),
                AgentContextAssemblerService.TurnContextOptions.empty());
        LocalDateTime next = cronService.nextFireTime(agg.getCronExpression(), LocalDateTime.now());
        agg.recordExecution(task.getId(), task.getStatus().name(), next);
        scheduleRepository.update(agg);
        return agg;
    }

    private ScheduledAgentTaskAggregate mustOwn(String id) {
        ScheduledAgentTaskAggregate agg = scheduleRepository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                        "Schedule not found: " + id));
        String tenantId = AgentAuthContext.currentTenantId();
        if (agg.getTenantId() != null && !agg.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }
}
