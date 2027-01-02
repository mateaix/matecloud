package vip.mate.system.authz.infrastructure.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import vip.mate.system.authz.infrastructure.config.AuthzServerProperties;
import vip.mate.system.authz.infrastructure.dao.AuthzTenantSeqDao;
import vip.mate.system.authz.infrastructure.dao.po.AuthzTenantSeqPO;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Dual-watermark manager ({@code orgRev} + {@code objRev} + {@code globalRev}) with
 * Redis Lua monotonic bump and Redisson {@link RTopic} cross-node sync (RFC-065 §6.2).
 *
 * <p>Gracefully operates in-process when Redis/Redisson is absent (e.g. H2 unit tests).
 */
@Slf4j
public class AuthzWatermarkManager {

    private static final String TOPIC = "mate:authz:rev-sync";
    private static final String GLOBAL_REV_PREFIX = "mate:authz:globalrev:";
    private static final String ORG_REV_PREFIX = "mate:authz:orgrev:";
    private static final String OBJ_REV_PREFIX = "mate:authz:objrev:";

    private static final DefaultRedisScript<Long> MAX_SET_SCRIPT = new DefaultRedisScript<>(
            "local cur = tonumber(redis.call('GET', KEYS[1]) or '0') " +
                    "local nxt = tonumber(ARGV[1]) " +
                    "if nxt > cur then redis.call('SET', KEYS[1], ARGV[1]); " +
                    "if tonumber(ARGV[2]) > 0 then redis.call('EXPIRE', KEYS[1], tonumber(ARGV[2])) end; " +
                    "return nxt end; return cur",
            Long.class);

    private final AuthzServerProperties properties;
    private final AuthzTenantSeqDao seqDao;
    private final StringRedisTemplate redisTemplate;
    private final RedissonClient redissonClient;
    private final String instanceId = UUID.randomUUID().toString();

    private final ConcurrentHashMap<String, AtomicLong> localGlobalRev = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> localOrgRev = new ConcurrentHashMap<>();
    private final Cache<String, Long> localObjRev;

    public AuthzWatermarkManager(AuthzServerProperties properties,
                                 AuthzTenantSeqDao seqDao,
                                 ObjectProvider<StringRedisTemplate> redisProvider,
                                 ObjectProvider<RedissonClient> redissonProvider) {
        this(properties, seqDao,
                redisProvider == null ? null : redisProvider.getIfAvailable(),
                redissonProvider == null ? null : redissonProvider.getIfAvailable());
    }

    public AuthzWatermarkManager(AuthzServerProperties properties,
                                 AuthzTenantSeqDao seqDao,
                                 StringRedisTemplate redisTemplate,
                                 RedissonClient redissonClient) {
        this.properties = properties;
        this.seqDao = seqDao;
        this.redisTemplate = redisTemplate;
        this.redissonClient = redissonClient;
        this.localObjRev = Caffeine.newBuilder()
                .maximumSize(properties.getCache().getObjRevL1MaxSize())
                .expireAfterWrite(Duration.ofSeconds(properties.getCache().getObjRevTtlSeconds()))
                .build();
    }

    @PostConstruct
    public void subscribe() {
        if (redissonClient == null) {
            return;
        }
        try {
            RTopic topic = redissonClient.getTopic(TOPIC);
            topic.addListener(AuthzRevisionSyncMessage.class, (ch, msg) -> {
                if (msg == null || instanceId.equals(msg.getOrigin())) {
                    return;
                }
                applyLocal(msg.getTenantId(), msg.getObjectType(), msg.getObjectId(),
                        msg.isContainer(), msg.getRevision());
            });
            log.info("[authz] Subscribed dual-watermark sync topic (instance={})", instanceId);
        } catch (Exception e) {
            log.warn("[authz] Failed to subscribe watermark sync topic: {}", e.getMessage());
        }
    }

    public record WatermarkSnapshot(long globalRev, long orgRev, long effectiveObjRev) {
    }

    public WatermarkSnapshot snapshot(String tenantId, String objectType, String objectId) {
        long gRev = localGlobalRev.computeIfAbsent(tenantId, k -> new AtomicLong(0L)).get();
        long oRev = localOrgRev.computeIfAbsent(tenantId, k -> new AtomicLong(0L)).get();
        if (redisTemplate != null && oRev == 0L && gRev == 0L) {
            // Cold node or Redis restart recovery: pull from Redis or DB seq.
            refreshFromRedisOrDb(tenantId);
            gRev = localGlobalRev.get(tenantId).get();
            oRev = localOrgRev.get(tenantId).get();
        }
        if (objectType == null || objectId == null) {
            return new WatermarkSnapshot(gRev, oRev, oRev);
        }
        String objKey = objCacheKey(tenantId, objectType, objectId);
        Long objRev = localObjRev.getIfPresent(objKey);
        if (objRev == null) {
            // Pin the object's observed watermark once in the bounded L1 map so mutations
            // to OTHER objects (which bump globalRev) do not invalidate this hot object's cache.
            // If Redis is available, pull its exact objrev; otherwise conservatively seed with gRev.
            long seeded = readObjRevFromRedisOrDefault(tenantId, objectType, objectId, oRev, gRev);
            Long raced = localObjRev.asMap().putIfAbsent(objKey, seeded);
            objRev = raced == null ? seeded : Math.max(raced, seeded);
        }
        return new WatermarkSnapshot(gRev, oRev, Math.max(oRev, objRev));
    }

    private long readObjRevFromRedisOrDefault(String tenantId, String objectType, String objectId,
                                              long oRev, long gRev) {
        if (redisTemplate != null) {
            try {
                String raw = redisTemplate.opsForValue()
                        .get(OBJ_REV_PREFIX + tenantId + ":" + objectType + ":" + objectId);
                if (raw != null && !raw.isBlank()) {
                    return Long.parseLong(raw);
                }
                // Key absent in Redis means no per-object mutation within objRev TTL:
                // still use orgRev (if Redis is authoritative), safe against container changes.
                return oRev;
            } catch (Exception e) {
                log.trace("[authz] Redis objrev read failed for {}:{}: {}", objectType, objectId, e.getMessage());
            }
        }
        return gRev;
    }

    public long currentGlobalRev(String tenantId) {
        return localGlobalRev.computeIfAbsent(tenantId, k -> new AtomicLong(0L)).get();
    }

    public long refreshGlobalRevFromRedis(String tenantId) {
        long gRev = currentGlobalRev(tenantId);
        if (redisTemplate != null) {
            try {
                String gStr = redisTemplate.opsForValue().get(GLOBAL_REV_PREFIX + tenantId);
                String oStr = redisTemplate.opsForValue().get(ORG_REV_PREFIX + tenantId);
                if (gStr == null || oStr == null) {
                    return refreshFromRedisOrDb(tenantId);
                }
                long rGlobal = Long.parseLong(gStr);
                long rOrg = Long.parseLong(oStr);
                bumpAtomic(localGlobalRev, tenantId, rGlobal);
                bumpAtomic(localOrgRev, tenantId, rOrg);
                return rGlobal;
            } catch (Exception e) {
                log.warn("[authz] Redis watermark refresh failed for tenant={}: {}", tenantId, e.getMessage());
            }
        }
        return Math.max(gRev, queryDbGlobalRev(tenantId));
    }

    public long queryDbGlobalRev(String tenantId) {
        if (seqDao == null) {
            return currentGlobalRev(tenantId);
        }
        AuthzTenantSeqPO row = seqDao.selectByTenantId(tenantId);
        if (row == null || row.getGlobalRevision() == null) {
            return 0L;
        }
        long dbGlobal = row.getGlobalRevision();
        long dbOrg = row.getOrgRevision() == null ? 0L : row.getOrgRevision();
        bumpAtomic(localGlobalRev, tenantId, dbGlobal);
        bumpAtomic(localOrgRev, tenantId, dbOrg);
        return dbGlobal;
    }

    public void onCommitted(String tenantId, String objectType, String objectId, boolean container, long newRev) {
        applyLocal(tenantId, objectType, objectId, container, newRev);
        if (redisTemplate != null) {
            try {
                luaMaxSet(GLOBAL_REV_PREFIX + tenantId, newRev, 0L);
                if (container) {
                    luaMaxSet(ORG_REV_PREFIX + tenantId, newRev, 0L);
                } else if (objectType != null && objectId != null) {
                    luaMaxSet(OBJ_REV_PREFIX + tenantId + ":" + objectType + ":" + objectId,
                            newRev, properties.getCache().getObjRevTtlSeconds());
                }
            } catch (Exception e) {
                log.warn("[authz] Redis watermark bump failed for tenant={}, rev={}: {}",
                        tenantId, newRev, e.getMessage());
            }
        }
        if (redissonClient != null) {
            try {
                redissonClient.getTopic(TOPIC).publish(
                        new AuthzRevisionSyncMessage(instanceId, tenantId, objectType, objectId, container, newRev));
            } catch (Exception e) {
                log.warn("[authz] Watermark broadcast failed for tenant={}, rev={}: {}",
                        tenantId, newRev, e.getMessage());
            }
        }
    }

    void applyLocal(String tenantId, String objectType, String objectId, boolean container, long newRev) {
        bumpAtomic(localGlobalRev, tenantId, newRev);
        if (container) {
            bumpAtomic(localOrgRev, tenantId, newRev);
        } else if (objectType != null && objectId != null) {
            String key = objCacheKey(tenantId, objectType, objectId);
            localObjRev.asMap().merge(key, newRev, Math::max);
        }
    }

    private long refreshFromRedisOrDb(String tenantId) {
        long dbGlobal = 0L;
        long dbOrg = 0L;
        if (seqDao != null) {
            AuthzTenantSeqPO row = seqDao.selectByTenantId(tenantId);
            if (row != null) {
                dbGlobal = row.getGlobalRevision() == null ? 0L : row.getGlobalRevision();
                dbOrg = row.getOrgRevision() == null ? 0L : row.getOrgRevision();
            }
        }
        // On Redis restart/eviction, align orgRev upward to dbGlobal so stale object caches cannot resurrect.
        long safeOrg = Math.max(dbOrg, dbGlobal);
        if (redisTemplate != null) {
            try {
                luaMaxSet(GLOBAL_REV_PREFIX + tenantId, dbGlobal, 0L);
                luaMaxSet(ORG_REV_PREFIX + tenantId, safeOrg, 0L);
            } catch (Exception e) {
                log.warn("[authz] Redis seed from DB failed for tenant={}: {}", tenantId, e.getMessage());
            }
        }
        bumpAtomic(localGlobalRev, tenantId, dbGlobal);
        bumpAtomic(localOrgRev, tenantId, safeOrg);
        return dbGlobal;
    }

    private void luaMaxSet(String key, long rev, long ttlSeconds) {
        redisTemplate.execute(MAX_SET_SCRIPT, List.of(key), Long.toString(rev), Long.toString(ttlSeconds));
    }

    private static void bumpAtomic(ConcurrentHashMap<String, AtomicLong> map, String tenantId, long rev) {
        map.computeIfAbsent(tenantId, k -> new AtomicLong(0L)).accumulateAndGet(rev, Math::max);
    }

    private static String objCacheKey(String tenantId, String objectType, String objectId) {
        return tenantId + ":" + objectType + ":" + objectId;
    }
}
