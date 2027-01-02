package vip.mate.system.authz.infrastructure.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import vip.mate.system.authz.infrastructure.dao.po.AuthzTenantSeqPO;

/**
 * Tenant-scoped monotonic sequence row DAO (RFC-065 P0-1).
 * Uses {@code FOR UPDATE} row locks to guarantee commit order equals revision order.
 */
public interface AuthzTenantSeqDao extends BaseMapper<AuthzTenantSeqPO> {

    @Insert("INSERT IGNORE INTO mate_authz_tenant_seq (tenant_id, global_revision, org_revision) VALUES (#{tenantId}, 0, 0)")
    int insertIgnore(@Param("tenantId") String tenantId);

    @Select("SELECT tenant_id, global_revision, org_revision, updated_at FROM mate_authz_tenant_seq WHERE tenant_id = #{tenantId} FOR UPDATE")
    AuthzTenantSeqPO selectForUpdate(@Param("tenantId") String tenantId);

    @Select("SELECT tenant_id, global_revision, org_revision, updated_at FROM mate_authz_tenant_seq WHERE tenant_id = #{tenantId}")
    AuthzTenantSeqPO selectByTenantId(@Param("tenantId") String tenantId);

    @Update("UPDATE mate_authz_tenant_seq SET global_revision = #{globalRevision}, org_revision = #{orgRevision} WHERE tenant_id = #{tenantId}")
    int updateRevisions(@Param("tenantId") String tenantId,
                        @Param("globalRevision") long globalRevision,
                        @Param("orgRevision") long orgRevision);
}
