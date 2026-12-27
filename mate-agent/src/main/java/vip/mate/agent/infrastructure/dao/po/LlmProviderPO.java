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
@TableName("mate_agent_llm_provider")
public class LlmProviderPO {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String tenantId;
    private String providerCode;
    private String displayName;
    private String protocol;
    private String purpose;
    private String baseUrl;
    private String encryptedApiKey;
    private String modelsJson;
    private String defaultModel;
    private Integer isActive;
    private Integer enabled;
    private String lastTestStatus;
    private String lastTestMessage;
    private Long lastTestLatencyMs;
    private Integer priority;
    private Integer failoverEnabled;
    private Integer streamUsage;
    private String note;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
