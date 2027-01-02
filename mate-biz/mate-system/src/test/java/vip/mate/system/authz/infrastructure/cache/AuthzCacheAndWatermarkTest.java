package vip.mate.system.authz.infrastructure.cache;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import vip.mate.system.authz.domain.model.CheckEvalResult;
import vip.mate.system.authz.infrastructure.config.AuthzServerProperties;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthzCacheAndWatermarkTest {

    @Test
    void dualWatermarkIsolatesSingleObjectMutations() {
        AuthzServerProperties props = new AuthzServerProperties();
        AuthzWatermarkManager wm = new AuthzWatermarkManager(props, null, (StringRedisTemplate) null, null);
        AuthzCheckCache cache = new AuthzCheckCache(props, wm, (StringRedisTemplate) null);

        Instant now = Instant.now();
        // Warm cache for p1 and p2
        assertThat(cache.getOrCompute("t1", "v1", "project", "p1", "can_read", "user:u1", now,
                () -> CheckEvalResult.allow(null, List.of(), 0, 1)).tier()).isEqualTo("DB");
        assertThat(cache.getOrCompute("t1", "v1", "project", "p2", "can_read", "user:u1", now,
                () -> CheckEvalResult.allow(null, List.of(), 0, 1)).tier()).isEqualTo("DB");

        // Mutate only p1 — p2 MUST remain an L1 hit!
        wm.onCommitted("t1", "project", "p1", false, 5L);
        assertThat(cache.getOrCompute("t1", "v1", "project", "p1", "can_read", "user:u1", now,
                () -> CheckEvalResult.deny(null, List.of(), 0, 1)).tier()).isEqualTo("DB");
        assertThat(cache.getOrCompute("t1", "v1", "project", "p2", "can_read", "user:u1", now,
                () -> CheckEvalResult.deny(null, List.of(), 0, 1)).tier()).isEqualTo("L1");

        // Mutate container (orgRev) — p2 invalidates!
        wm.onCommitted("t1", null, null, true, 6L);
        assertThat(cache.getOrCompute("t1", "v1", "project", "p2", "can_read", "user:u1", now,
                () -> CheckEvalResult.deny(null, List.of(), 0, 1)).tier()).isEqualTo("DB");
    }

    @Test
    void staleWriteGuardSkipsBackfillWhenWatermarkAdvancedDuringLoad() {
        AuthzServerProperties props = new AuthzServerProperties();
        AuthzWatermarkManager wm = new AuthzWatermarkManager(props, null, (StringRedisTemplate) null, null);
        AuthzCheckCache cache = new AuthzCheckCache(props, wm, (StringRedisTemplate) null);

        Instant now = Instant.now();
        // Simulate revocation bumping watermark mid-evaluation.
        var res = cache.getOrCompute("t1", "v1", "project", "p1", "can_read", "user:u1", now, () -> {
            wm.onCommitted("t1", "project", "p1", false, 10L);
            return CheckEvalResult.allow(null, List.of(), 0, 1);
        });
        assertThat(res.tier()).isEqualTo("DB");

        // Next call MUST recompute (not hit stale ALLOW).
        var next = cache.getOrCompute("t1", "v1", "project", "p1", "can_read", "user:u1", now,
                () -> CheckEvalResult.deny(null, List.of(), 0, 1));
        assertThat(next.tier()).isEqualTo("DB");
        assertThat(next.result().allowed()).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void clampsL2TtlForExpiringConditionAndSkipsNearExpiry() {
        AuthzServerProperties props = new AuthzServerProperties();
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);

        AuthzWatermarkManager wm = new AuthzWatermarkManager(props, null, (StringRedisTemplate) null, null);
        AuthzCheckCache cache = new AuthzCheckCache(props, wm, redis);

        Instant now = Instant.parse("2027-01-01T00:00:00Z");
        cache.getOrCompute("t1", "v1", "connector", "c1", "can_use", "user:u1", now,
                () -> CheckEvalResult.allow(now.plusSeconds(15), List.of(), 0, 1));
        verify(ops).set(any(), eq("1:" + now.plusSeconds(15).toEpochMilli()), eq(Duration.ofSeconds(15)));

        // Within 1s of expiry → skip caching completely.
        cache.getOrCompute("t1", "v1", "connector", "c2", "can_use", "user:u1", now,
                () -> CheckEvalResult.allow(now.plusMillis(500), List.of(), 0, 1));
        verify(ops, never()).set(any(), eq("1:" + now.plusMillis(500).toEpochMilli()), any(Duration.class));
    }

    @Test
    void singleflightCoalescesConcurrentMisses() throws Exception {
        AuthzServerProperties props = new AuthzServerProperties();
        AuthzWatermarkManager wm = new AuthzWatermarkManager(props, null, (StringRedisTemplate) null, null);
        AuthzCheckCache cache = new AuthzCheckCache(props, wm, (StringRedisTemplate) null);

        AtomicInteger calls = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(5);
        Instant now = Instant.now();

        try (ExecutorService pool = Executors.newFixedThreadPool(5)) {
            for (int i = 0; i < 5; i++) {
                pool.submit(() -> {
                    try {
                        start.await();
                        cache.getOrCompute("t1", "v1", "project", "hot", "can_read", "user:u1", now, () -> {
                            calls.incrementAndGet();
                            try {
                                Thread.sleep(50);
                            } catch (InterruptedException ignored) {
                            }
                            return CheckEvalResult.allow(null, List.of(), 0, 1);
                        });
                    } catch (InterruptedException ignored) {
                    } finally {
                        done.countDown();
                    }
                });
            }
            start.countDown();
            done.await();
        }
        assertThat(calls.get()).isEqualTo(1);
    }
}
