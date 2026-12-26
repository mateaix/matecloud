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
@TableName("mate_agent_profile")
public class AgentProfilePO {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String tenantId;
    private String code;
    private String name;
    private String nameEn;
    private String kind;
    private String roleType;
    private String description;
    private String icon;
    private String modelCode;
    private String systemPrompt;
    private String hitlPolicy;
    private String riskCeiling;
    private String toolAllowlistJson;
    private String memberIdsJson;
    private Integer enabled;
    private Integer builtIn;
    private Integer sort;
    private String mbtiType;
    private String shareScope;
    private String forkedFromId;
    private Integer forkCount;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
