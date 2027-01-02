package vip.mate.system.authz.infrastructure.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import vip.mate.system.authz.infrastructure.dao.po.AuthzModelPO;

import java.util.List;

/**
 * Explicit {@code tenant_id} binding on every query (never relies on MateTenantLineHandler).
 */
public interface AuthzModelDao extends BaseMapper<AuthzModelPO> {

    @Select("SELECT id, tenant_id, model_version, dsl_text, compiled_ast_json, status, remark, created_by, created_at, updated_at " +
            "FROM mate_authz_model WHERE tenant_id = #{tenantId} AND status = 'ACTIVE' LIMIT 1")
    AuthzModelPO findActive(@Param("tenantId") String tenantId);

    @Select("SELECT id, tenant_id, model_version, dsl_text, compiled_ast_json, status, remark, created_by, created_at, updated_at " +
            "FROM mate_authz_model WHERE tenant_id = #{tenantId} AND model_version = #{modelVersion} LIMIT 1")
    AuthzModelPO findByVersion(@Param("tenantId") String tenantId, @Param("modelVersion") String modelVersion);

    @Select("SELECT id, tenant_id, model_version, dsl_text, compiled_ast_json, status, remark, created_by, created_at, updated_at " +
            "FROM mate_authz_model WHERE tenant_id = #{tenantId} ORDER BY created_at DESC")
    List<AuthzModelPO> listByTenant(@Param("tenantId") String tenantId);

    @Update("UPDATE mate_authz_model SET status = 'ARCHIVED' WHERE tenant_id = #{tenantId} AND status = 'ACTIVE'")
    int archiveActive(@Param("tenantId") String tenantId);

    @Update("UPDATE mate_authz_model SET status = 'ACTIVE' WHERE tenant_id = #{tenantId} AND model_version = #{modelVersion}")
    int markActive(@Param("tenantId") String tenantId, @Param("modelVersion") String modelVersion);
}
