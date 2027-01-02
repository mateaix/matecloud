package vip.mate.system.authz.infrastructure.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import vip.mate.system.authz.domain.model.CheckEvalResult;
import vip.mate.system.authz.infrastructure.config.AuthzServerProperties;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Two-tier (L1 Caffeine + L2 Redis) Check cache with:
 * <ul>
 *   <li>Dual-watermark key binding ({@code orgRev} + {@code effectiveObjRev})</li>
 *   <li>Singleflight request coalescing for hot objects</li>
 *   <li>Snapshot re-check before backfill to prevent stale-write races (RFC-065 P0-1)</li>
 *   <li>Dynamic TTL clamping for time-bound conditions ({@code validUntil}, RFC-065 P1-4)</li>
 * </ul>
 */
@Slf4j
public class AuthzCheckCache {

    private static final String L2_PREFIX = "mate:authz:chk:";
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

    public record CachedEntry(boolean allowed, Long validUntilEpochMs) {
    }

    public record LookupResult(CheckEvalResult result, String tier) {
    }

    private final AuthzServerProperties properties;
    private final AuthzWatermarkManager watermarkManager;
    private final StringRedisTemplate redisTemplate;
    private final Cache<String, CachedEntry> l1Cache;
    private final ConcurrentHashMap<String, CompletableFuture<CheckEvalResult>> inFlight = new ConcurrentHashMap<>();

    public AuthzCheckCache(AuthzServerProperties properties,
                           AuthzWatermarkManager watermarkManager,
                           ObjectProvider<StringRedisTemplate> redisProvider) {
        this(properties, watermarkManager, redisProvider == null ? null : redisProvider.getIfAvailable());
    }

    public AuthzCheckCache(AuthzServerProperties properties,
                           AuthzWatermarkManager watermarkManager,
                           StringRedisTemplate redisTemplate) {
        this.properties = properties;
        this.watermarkManager = watermarkManager;
        this.redisTemplate = redisTemplate;
        this.l1Cache = Caffeine.newBuilder()
                .maximumSize(properties.getCache().getL1MaxSize())
                .expireAfterWrite(Duration.ofSeconds(properties.getCache().getL1TtlSeconds()))
                .build();
    }

    public String buildKey(String tenantId, String modelVersion,
                           AuthzWatermarkManager.WatermarkSnapshot snap,
                           String objectType, String objectId, String relation,
                           String subjectFormatted) {
        String raw = objectType + ":" + objectId + "#" + relation + "@" + subjectFormatted;
        return tenantId + ":" + modelVersion + ":" + snap.orgRev() + ":" + snap.effectiveObjRev() + ":" + shortHash(raw);
    }

    public LookupResult getOrCompute(String tenantId,
                                     String modelVersion,
                                     String objectType,
                                     String objectId,
                                     String relation,
                                     String subjectFormatted,
                                     Instant serverNow,
                                     Supplier<CheckEvalResult> loader) {
        AuthzWatermarkManager.WatermarkSnapshot snap = watermarkManager.snapshot(tenantId, objectType, objectId);
        String key = buildKey(tenantId, modelVersion, snap, objectType, objectId, relation, subjectFormatted);

        // 1. L1 lookup
        CachedEntry l1 = l1Cache.getIfPresent(key);
        if (l1 != null && isStillValid(l1, serverNow)) {
            return new LookupResult(toResult(l1), "L1");
        }

        // 2. L2 lookup
        if (redisTemplate != null) {
            try {
                String raw = redisTemplate.opsForValue().get(L2_PREFIX + key);
                CachedEntry l2 = decodeEntry(raw);
                if (l2 != null && isStillValid(l2, serverNow)) {
                    l1Cache.put(key, l2);
                    return new LookupResult(toResult(l2), "L2");
                }
            } catch (Exception e) {
                log.trace("[authz] L2 check cache read error: {}", e.getMessage());
            }
        }

        // 3. Singleflight DB compute + watermark guard before backfill
        CompletableFuture<CheckEvalResult> ownFuture = new CompletableFuture<>();
        CompletableFuture<CheckEvalResult> existing = inFlight.putIfAbsent(key, ownFuture);
        if (existing != null) {
            return new LookupResult(existing.join(), "SINGLEFLIGHT");
        }
        try {
            CheckEvalResult computed = loader.get();
            // Stale-write guard: only backfill if watermarks did not advance during evaluation.
            AuthzWatermarkManager.WatermarkSnapshot after = watermarkManager.snapshot(tenantId, objectType, objectId);
            if (after.orgRev() == snap.orgRev() && after.effectiveObjRev() == snap.effectiveObjRev()) {
                storeWithClampedTtl(key, computed, serverNow);
            }
            ownFuture.complete(computed);
            return new LookupResult(computed, "DB");
        } catch (Throwable t) {
            ownFuture.completeExceptionally(t);
            throw t;
        } finally {
            inFlight.remove(key, ownFuture);
        }
    }

    private void storeWithClampedTtl(String key, CheckEvalResult res, Instant now) {
        long defaultL2Seconds = properties.getCache().getL2TtlSeconds();
        long ttlSeconds = defaultL2Seconds;
        Long validUntilMs = null;
        if (res.validUntil() != null) {
            long remainingMs = Duration.between(now, res.validUntil()).toMillis();
            if (remainingMs <= 1000L) {
                // Too close to expiry — skip caching completely.
                return;
            }
            ttlSeconds = Math.min(defaultL2Seconds, remainingMs / 1000L);
            validUntilMs = res.validUntil().toEpochMilli();
        }
        CachedEntry entry = new CachedEntry(res.allowed(), validUntilMs);
        l1Cache.put(key, entry);
        if (redisTemplate != null && ttlSeconds > 0) {
            try {
                redisTemplate.opsForValue().set(
                        L2_PREFIX + key,
                        encodeEntry(entry),
                        Duration.ofSeconds(ttlSeconds));
            } catch (Exception e) {
                log.trace("[authz] L2 check cache write error: {}", e.getMessage());
            }
        }
    }

    private static boolean isStillValid(CachedEntry entry, Instant now) {
        return entry.validUntilEpochMs() == null || now.toEpochMilli() < entry.validUntilEpochMs();
    }

    private static CheckEvalResult toResult(CachedEntry entry) {
        Instant validUntil = entry.validUntilEpochMs() == null ? null : Instant.ofEpochMilli(entry.validUntilEpochMs());
        return new CheckEvalResult(entry.allowed(), validUntil, List.of(), 0, 0);
    }

    private static String encodeEntry(CachedEntry entry) {
        return (entry.allowed() ? "1" : "0") + ":"
                + (entry.validUntilEpochMs() == null ? "" : entry.validUntilEpochMs());
    }

    private static CachedEntry decodeEntry(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        int idx = raw.indexOf(':');
        if (idx <= 0) {
            return null;
        }
        boolean allowed = "1".equals(raw.substring(0, idx));
        String expStr = raw.substring(idx + 1);
        Long exp = expStr.isEmpty() ? null : Long.parseLong(expStr);
        return new CachedEntry(allowed, exp);
    }

    private static String shortHash(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            byte[] first12 = new byte[12];
            System.arraycopy(digest, 0, first12, 0, 12);
            return B64.encodeToString(first12);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
