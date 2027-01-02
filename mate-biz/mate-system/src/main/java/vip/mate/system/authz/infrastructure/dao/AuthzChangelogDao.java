package vip.mate.system.authz.infrastructure.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import vip.mate.system.authz.infrastructure.dao.po.AuthzChangelogPO;

import java.util.List;

/**
 * Explicit {@code tenant_id} binding on every query (never relies on MateTenantLineHandler).
 */
public interface AuthzChangelogDao extends BaseMapper<AuthzChangelogPO> {

    @Select("SELECT id, tenant_id, revision, op, object_type, object_id, relation, subject_type, subject_id, " +
            "subject_relation, condition_name, operator_id, trace_id, created_at " +
            "FROM mate_authz_changelog WHERE tenant_id = #{tenantId} ORDER BY revision DESC LIMIT #{limit}")
    List<AuthzChangelogPO> listRecent(@Param("tenantId") String tenantId, @Param("limit") int limit);
}
