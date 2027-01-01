package vip.mate.agent.infrastructure.dao.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("mate_agent_task_share")
public class TaskSharePO {

    @TableId(type = IdType.INPUT)
    private String id;

    @TableField("tenant_id")
    private String tenantId;

    @TableField("task_id")
    private String taskId;

    @TableField("share_token")
    private String shareToken;

    @TableField("title")
    private String title;

    @TableField("created_by")
    private String createdBy;

    @TableField("expires_at")
    private LocalDateTime expiresAt;

    @TableField("revoked")
    private Integer revoked;

    @TableField("view_count")
    private Long viewCount;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
