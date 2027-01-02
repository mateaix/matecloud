package vip.mate.system.authz.infrastructure.cache;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import vip.mate.base.authz.SubjectRef;
import vip.mate.system.authz.infrastructure.config.AuthzServerProperties;
import vip.mate.system.authz.infrastructure.dao.AuthzTupleDao;
import vip.mate.system.authz.infrastructure.dao.po.AuthzTuplePO;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Lightweight Leopard-style inverted userset closure cache (RFC-065 §6.5).
 *
 * <p>Keyed by {@code orgRev} so any container/org/dept change automatically invalidates stale closures.
 */
@Slf4j
public class LeopardClosureCache {

    private static final String PREFIX = "mate:authz:subsets:";
    private static final int MAX_HOPS = 8;
    private static final int MAX_CLOSURE_SIZE = 500;

    private final AuthzServerProperties properties;
    private final AuthzWatermarkManager watermarkManager;
    private final AuthzTupleDao tupleDao;
    private final StringRedisTemplate redisTemplate;

    public LeopardClosureCache(AuthzServerProperties properties,
                               AuthzWatermarkManager watermarkManager,
                               AuthzTupleDao tupleDao,
                               ObjectProvider<StringRedisTemplate> redisProvider) {
        this(properties, watermarkManager, tupleDao, redisProvider == null ? null : redisProvider.getIfAvailable());
    }

    public LeopardClosureCache(AuthzServerProperties properties,
                               AuthzWatermarkManager watermarkManager,
                               AuthzTupleDao tupleDao,
                               StringRedisTemplate redisTemplate) {
        this.properties = properties;
        this.watermarkManager = watermarkManager;
        this.tupleDao = tupleDao;
        this.redisTemplate = redisTemplate;
    }

    public Set<String> getClosure(String tenantId, SubjectRef subject) {
        if (subject == null || subject.isWildcard()) {
            return Collections.emptySet();
        }
        long orgRev = watermarkManager.snapshot(tenantId, subject.type(), subject.id()).orgRev();
        String key = PREFIX + tenantId + ":" + orgRev + ":" + subject.format();

        if (redisTemplate != null) {
            try {
                Set<String> cached = redisTemplate.opsForSet().members(key);
                if (cached != null && !cached.isEmpty()) {
                    if (cached.size() == 1 && cached.contains("__NONE__")) {
                        return Collections.emptySet();
                    }
                    return cached;
                }
            } catch (Exception e) {
                log.trace("[authz] Leopard cache read failed: {}", e.getMessage());
            }
        }

        Set<String> computed = computeBoundedClosure(tenantId, subject);
        if (redisTemplate != null) {
            try {
                Duration ttl = Duration.ofSeconds(properties.getCache().getSubsetsTtlSeconds());
                if (computed.isEmpty()) {
                    redisTemplate.opsForSet().add(key, "__NONE__");
                } else {
                    redisTemplate.opsForSet().add(key, computed.toArray(new String[0]));
                }
                redisTemplate.expire(key, ttl);
            } catch (Exception e) {
                log.trace("[authz] Leopard cache write failed: {}", e.getMessage());
            }
        }
        return computed;
    }

    private Set<String> computeBoundedClosure(String tenantId, SubjectRef start) {
        Set<String> closure = new LinkedHashSet<>();
        Deque<SubjectRef> queue = new ArrayDeque<>();
        Deque<Integer> depths = new ArrayDeque<>();
        queue.add(start);
        depths.add(0);

        while (!queue.isEmpty() && closure.size() < MAX_CLOSURE_SIZE) {
            SubjectRef current = queue.poll();
            int depth = depths.poll();
            if (depth >= MAX_HOPS) {
                continue;
            }
            List<AuthzTuplePO> edges = tupleDao.findBySubject(
                    tenantId, current.type(), current.id(), current.relation(),
                    null, null, 200);
            for (AuthzTuplePO edge : edges) {
                // Only traverse configured container types for the closure cache.
                if (!properties.isContainerType(edge.getObjectType())) {
                    continue;
                }
                String usersetKey = edge.getObjectType() + ":" + edge.getObjectId() + "#" + edge.getRelation();
                if (closure.add(usersetKey)) {
                    if (closure.size() >= MAX_CLOSURE_SIZE) {
                        break;
                    }
                    queue.add(SubjectRef.ofUserset(edge.getObjectType(), edge.getObjectId(), edge.getRelation()));
                    depths.add(depth + 1);
                }
            }
        }
        return closure;
    }
}
