package vip.mate.agent.infrastructure.dao.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("mate_agent_tenant_quota")
public class TenantQuotaPO {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String tenantId;
    private Long dailyTokenLimit;
    private Long monthlyTokenLimit;
    private Integer maxConcurrentTasks;
    private Long tokensUsedToday;
    private Long tokensUsedMonth;
    private Integer tasksCreatedToday;
    private String quotaDate;
    private String quotaMonth;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
