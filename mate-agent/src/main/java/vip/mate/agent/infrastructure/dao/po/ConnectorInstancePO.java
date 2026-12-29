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
@TableName("mate_agent_connector")
public class ConnectorInstancePO {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String tenantId;
    private String kind;
    private String name;
    private String displayName;
    private String description;
    private String category;
    private String authKind;
    private String mcpMode;
    private String transportType;
    private String endpointUrl;
    private String configJson;
    private String encryptedCredentials;
    private String headersEncrypted;
    private String command;
    private String argsJson;
    private String envEncrypted;
    private String oauthJsonEncrypted;
    private String allowedToolsJson;
    private Integer defaultOpen;
    private String visibility;
    private String groupIdsJson;
    private String ownerUserId;
    private String avatarIcon;
    private String specFingerprint;
    private Integer cachedToolCount;
    private String cachedToolsJson;
    private String authStatus;
    private Integer timeoutMs;
    private Integer maxConcurrency;
    private Integer rateLimitQps;
    private Integer enabled;
    private String lastProbeStatus;
    private String lastProbeMessage;
    private LocalDateTime lastProbeAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
