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
@TableName("mate_agent_step")
public class AgentStepPO {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String taskId;
    private Integer stepNo;
    private String speakerAgentId;
    private String speakerName;
    private String kind;
    private String toolName;
    private String riskLevel;
    private String inputJson;
    private String contentSummary;
    private String artifactJson;
    private String status;
    private Long latencyMs;
    private Integer tokenCost;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
