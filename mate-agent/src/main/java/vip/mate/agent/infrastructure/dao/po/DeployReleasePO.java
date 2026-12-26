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
@TableName("mate_agent_release")
public class DeployReleasePO {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String tenantId;
    private String taskId;
    private String approvalId;
    private String serviceName;
    private String targetVersion;
    private String stableVersion;
    private Integer canaryWeight;
    private String status;
    private String preflightSummary;
    private String previousRuleJson;
    private String appliedRuleJson;
    private Double sloErrorRateMax;
    private Double sloP99MsMax;
    private Integer observationWindowSec;
    private Double observedErrorRate;
    private Double observedP99Ms;
    private Double observedQps;
    private String rollbackReason;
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
