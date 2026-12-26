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
@TableName("mate_agent_task")
public class AgentTaskPO {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String tenantId;
    private String ownerId;
    private String ownerName;
    private String agentId;
    private String agentCode;
    private String agentKind;
    private String title;
    private String goal;
    private String threadId;
    private String mode;
    private String hitlPolicy;
    private String status;
    private String planMarkdown;
    private Integer maxSteps;
    private Integer currentStep;
    private Integer maxRetries;
    private Integer retryCount;
    private Integer tokenBudget;
    private Integer tokensUsed;
    private String summary;
    private String errorMessage;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
