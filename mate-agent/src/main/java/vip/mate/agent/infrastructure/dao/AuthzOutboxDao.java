package vip.mate.agent.infrastructure.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import vip.mate.agent.infrastructure.dao.po.AuthzOutboxPO;

import java.time.LocalDateTime;
import java.util.List;

public interface AuthzOutboxDao extends BaseMapper<AuthzOutboxPO> {

    @Select("SELECT id, tenant_id, biz_key, payload_json, status, retry_count, next_retry_at, last_error, created_at, updated_at " +
            "FROM mate_authz_outbox WHERE tenant_id = #{tenantId} AND biz_key = #{bizKey} LIMIT 1")
    AuthzOutboxPO findByBizKey(@Param("tenantId") String tenantId, @Param("bizKey") String bizKey);

    @Select("SELECT id, tenant_id, biz_key, payload_json, status, retry_count, next_retry_at, last_error, created_at, updated_at " +
            "FROM mate_authz_outbox " +
            "WHERE status = 'PENDING' AND (next_retry_at IS NULL OR next_retry_at <= #{now}) " +
            "ORDER BY created_at ASC LIMIT #{limit}")
    List<AuthzOutboxPO> findDuePending(@Param("now") LocalDateTime now, @Param("limit") int limit);

    @Update("UPDATE mate_authz_outbox SET status = 'SENT', last_error = NULL, updated_at = #{now} WHERE id = #{id}")
    int markSent(@Param("id") String id, @Param("now") LocalDateTime now);

    @Update("UPDATE mate_authz_outbox SET status = #{status}, retry_count = #{retryCount}, " +
            "next_retry_at = #{nextRetryAt}, last_error = #{lastError}, updated_at = #{now} WHERE id = #{id}")
    int markFailed(@Param("id") String id,
                   @Param("status") String status,
                   @Param("retryCount") int retryCount,
                   @Param("nextRetryAt") LocalDateTime nextRetryAt,
                   @Param("lastError") String lastError,
                   @Param("now") LocalDateTime now);
}
