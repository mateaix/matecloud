package vip.mate.system.authz.infrastructure.adapter;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.RequiredArgsConstructor;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.system.authz.domain.dsl.AuthzSchema;
import vip.mate.system.authz.domain.dsl.DslParser;
import vip.mate.system.authz.domain.model.AuthzModel;
import vip.mate.system.authz.infrastructure.cache.AuthzWatermarkManager;
import vip.mate.system.authz.infrastructure.dao.AuthzModelDao;
import vip.mate.system.authz.infrastructure.dao.po.AuthzModelPO;

import java.time.Duration;

/**
 * Loads and caches compiled {@link AuthzSchema} keyed by {@code (tenantId, orgRev)}.
 */
@RequiredArgsConstructor
public class AuthzModelCache {

    private final AuthzModelDao modelDao;
    private final AuthzWatermarkManager watermarkManager;
    private final DslParser dslParser;

    private final Cache<String, AuthzModel> activeCache = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(Duration.ofMinutes(10))
            .build();

    public AuthzModel requireActiveModel(String tenantId) {
        long orgRev = watermarkManager.snapshot(tenantId, null, null).orgRev();
        String key = tenantId + ":" + orgRev;
        AuthzModel cached = activeCache.getIfPresent(key);
        if (cached != null) {
            return cached;
        }
        AuthzModelPO po = modelDao.findActive(tenantId);
        if (po == null) {
            throw new BizException(AuthzErrorCode.ACTIVE_MODEL_NOT_FOUND.getCode(),
                    "No active authorization model for tenant: " + tenantId);
        }
        AuthzModel model = toModel(po);
        activeCache.put(key, model);
        return model;
    }

    public AuthzModel findActiveOptional(String tenantId) {
        AuthzModelPO po = modelDao.findActive(tenantId);
        return po == null ? null : toModel(po);
    }

    public void evictTenant(String tenantId) {
        String prefix = tenantId + ":";
        activeCache.asMap().keySet().removeIf(k -> k.startsWith(prefix));
    }

    public AuthzModel toModel(AuthzModelPO po) {
        AuthzSchema schema = dslParser.parse(po.getDslText());
        return new AuthzModel(po.getId(), po.getTenantId(), po.getModelVersion(),
                po.getDslText(), schema, po.getStatus());
    }
}
