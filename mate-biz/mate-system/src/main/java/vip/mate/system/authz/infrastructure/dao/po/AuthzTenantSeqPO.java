package vip.mate.system.authz.infrastructure.dao.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("mate_authz_tenant_seq")
public class AuthzTenantSeqPO {

    @TableId("tenant_id")
    private String tenantId;

    @TableField("global_revision")
    private Long globalRevision;

    @TableField("org_revision")
    private Long orgRevision;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
