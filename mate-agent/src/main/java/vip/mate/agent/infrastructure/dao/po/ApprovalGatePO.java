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
@TableName("mate_agent_approval")
public class ApprovalGatePO {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String tenantId;
    private String taskId;
    private String stepId;
    private String agentId;
    private String toolName;
    private String riskLevel;
    private String title;
    private String summary;
    private String payloadJson;
    private String rollbackPlan;
    private String status;
    private String decidedBy;
    private String decisionComment;
    private LocalDateTime decidedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
