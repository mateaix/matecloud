package vip.mate.system.authz.infrastructure.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import vip.mate.system.authz.infrastructure.dao.po.AuthzTuplePO;

import java.util.Collection;
import java.util.List;

/**
 * Explicit {@code tenant_id} binding on every query (never relies on MateTenantLineHandler).
 */
public interface AuthzTupleDao extends BaseMapper<AuthzTuplePO> {

    @Select("SELECT id, tenant_id, object_type, object_id, relation, subject_type, subject_id, subject_relation, " +
            "condition_name, condition_context_json, created_revision, created_at " +
            "FROM mate_authz_tuple " +
            "WHERE tenant_id = #{tenantId} AND object_type = #{objectType} AND object_id = #{objectId} " +
            "AND relation = #{relation} AND subject_type = #{subjectType} AND subject_id = #{subjectId} " +
            "AND subject_relation = #{subjectRelation} LIMIT 1")
    AuthzTuplePO findDirect(@Param("tenantId") String tenantId,
                            @Param("objectType") String objectType,
                            @Param("objectId") String objectId,
                            @Param("relation") String relation,
                            @Param("subjectType") String subjectType,
                            @Param("subjectId") String subjectId,
                            @Param("subjectRelation") String subjectRelation);

    @Select("SELECT id, tenant_id, object_type, object_id, relation, subject_type, subject_id, subject_relation, " +
            "condition_name, condition_context_json, created_revision, created_at " +
            "FROM mate_authz_tuple " +
            "WHERE tenant_id = #{tenantId} AND object_type = #{objectType} AND object_id = #{objectId} " +
            "AND relation = #{relation}")
    List<AuthzTuplePO> findByObjectAndRelation(@Param("tenantId") String tenantId,
                                               @Param("objectType") String objectType,
                                               @Param("objectId") String objectId,
                                               @Param("relation") String relation);

    @Select("<script>" +
            "SELECT id, tenant_id, object_type, object_id, relation, subject_type, subject_id, subject_relation, " +
            "condition_name, condition_context_json, created_revision, created_at " +
            "FROM mate_authz_tuple " +
            "WHERE tenant_id = #{tenantId} AND object_type = #{objectType} AND relation = #{relation} " +
            "AND object_id IN " +
            "<foreach collection='objectIds' item='oid' open='(' separator=',' close=')'>#{oid}</foreach>" +
            "</script>")
    List<AuthzTuplePO> findByObjectsAndRelation(@Param("tenantId") String tenantId,
                                                @Param("objectType") String objectType,
                                                @Param("objectIds") Collection<String> objectIds,
                                                @Param("relation") String relation);

    @Select("<script>" +
            "SELECT id, tenant_id, object_type, object_id, relation, subject_type, subject_id, subject_relation, " +
            "condition_name, condition_context_json, created_revision, created_at " +
            "FROM mate_authz_tuple " +
            "WHERE tenant_id = #{tenantId} AND subject_type = #{subjectType} AND subject_id = #{subjectId} " +
            "AND subject_relation = #{subjectRelation} " +
            "<if test='objectTypeFilter != null and objectTypeFilter != \"\"'> AND object_type = #{objectTypeFilter}</if>" +
            "<if test='relationFilter != null and relationFilter != \"\"'> AND relation = #{relationFilter}</if>" +
            " LIMIT #{limit}" +
            "</script>")
    List<AuthzTuplePO> findBySubject(@Param("tenantId") String tenantId,
                                     @Param("subjectType") String subjectType,
                                     @Param("subjectId") String subjectId,
                                     @Param("subjectRelation") String subjectRelation,
                                     @Param("objectTypeFilter") String objectTypeFilter,
                                     @Param("relationFilter") String relationFilter,
                                     @Param("limit") int limit);

    @Select("SELECT COUNT(1) FROM mate_authz_tuple WHERE tenant_id = #{tenantId} AND object_type = #{objectType}")
    long countByObjectType(@Param("tenantId") String tenantId, @Param("objectType") String objectType);

    @Select("SELECT COUNT(1) FROM mate_authz_tuple WHERE tenant_id = #{tenantId} AND object_type = #{objectType} AND relation = #{relation}")
    long countByObjectTypeAndRelation(@Param("tenantId") String tenantId,
                                      @Param("objectType") String objectType,
                                      @Param("relation") String relation);

    @Update("UPDATE mate_authz_tuple SET condition_name = #{conditionName}, condition_context_json = #{conditionContextJson}, " +
            "created_revision = #{createdRevision} WHERE id = #{id} AND tenant_id = #{tenantId}")
    int updateConditionAndRevision(@Param("id") String id,
                                   @Param("tenantId") String tenantId,
                                   @Param("conditionName") String conditionName,
                                   @Param("conditionContextJson") String conditionContextJson,
                                   @Param("createdRevision") long createdRevision);

    @Delete("DELETE FROM mate_authz_tuple " +
            "WHERE tenant_id = #{tenantId} AND object_type = #{objectType} AND object_id = #{objectId} " +
            "AND relation = #{relation} AND subject_type = #{subjectType} AND subject_id = #{subjectId} " +
            "AND subject_relation = #{subjectRelation}")
    int deleteDirect(@Param("tenantId") String tenantId,
                     @Param("objectType") String objectType,
                     @Param("objectId") String objectId,
                     @Param("relation") String relation,
                     @Param("subjectType") String subjectType,
                     @Param("subjectId") String subjectId,
                     @Param("subjectRelation") String subjectRelation);

    @Select("<script>" +
            "SELECT id, tenant_id, object_type, object_id, relation, subject_type, subject_id, subject_relation, " +
            "condition_name, condition_context_json, created_revision, created_at " +
            "FROM mate_authz_tuple WHERE tenant_id = #{tenantId} " +
            "<if test='objectType != null and objectType != \"\"'> AND object_type = #{objectType}</if>" +
            "<if test='objectId != null and objectId != \"\"'> AND object_id = #{objectId}</if>" +
            "<if test='relation != null and relation != \"\"'> AND relation = #{relation}</if>" +
            " ORDER BY created_revision DESC, created_at DESC LIMIT #{limit}" +
            "</script>")
    List<AuthzTuplePO> listRecent(@Param("tenantId") String tenantId,
                                  @Param("objectType") String objectType,
                                  @Param("objectId") String objectId,
                                  @Param("relation") String relation,
                                  @Param("limit") int limit);
}
