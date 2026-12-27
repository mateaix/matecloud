package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.valobj.LlmFailureKind;
import vip.mate.agent.domain.model.valobj.LlmHealthEntry;
import vip.mate.agent.domain.service.LlmHealthRegistry;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LlmHealthRegistryTest {

    private static class MutableClock extends Clock {
        final AtomicLong millis;

        MutableClock(long startMs) {
            this.millis = new AtomicLong(startMs);
        }

        void advanceSec(long sec) {
            millis.addAndGet(sec * 1000L);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis.get());
        }
    }

    @Test
    void providerScopedVsModelScopedCooldowns() {
        MutableClock clock = new MutableClock(1_000_000L);
        LlmHealthRegistry registry = new LlmHealthRegistry(clock);

        // Model-scoped timeout only cools down that model
        assertEquals(LlmFailureKind.TIMEOUT, registry.recordFailure("openai", "gpt-4o", 504, "gateway timeout"));
        assertFalse(registry.isAvailable("openai", "gpt-4o"));
        assertTrue(registry.isAvailable("openai", "gpt-4o-mini"));

        // Provider-scoped auth error cools down all models on that provider
        assertEquals(LlmFailureKind.AUTH, registry.recordFailure("deepseek", "deepseek-chat", 401, "invalid_api_key"));
        assertFalse(registry.isAvailable("deepseek", "deepseek-chat"));
        assertFalse(registry.isAvailable("deepseek", "deepseek-reasoner"));
    }

    @Test
    void exponentialCooldownLadderAndBadRequestDoesNotTrip() {
        MutableClock clock = new MutableClock(1_000_000L);
        LlmHealthRegistry registry = new LlmHealthRegistry(clock);

        assertEquals(LlmFailureKind.BAD_REQUEST, registry.recordFailure("openai", "gpt-4o", 400, "invalid param"));
        assertFalse(registry.shouldFailover(LlmFailureKind.BAD_REQUEST));
        assertTrue(registry.isAvailable("openai", "gpt-4o"));

        // 1st -> 60s
        registry.recordFailure("openai", "gpt-4o", 503, "service unavailable");
        assertEquals(60L, registry.cooldownRemainingSec("openai", "gpt-4o"));

        // 2nd -> 180s
        registry.recordFailure("openai", "gpt-4o", 503, "service unavailable");
        assertEquals(180L, registry.cooldownRemainingSec("openai", "gpt-4o"));

        // 3rd -> 450s
        registry.recordFailure("openai", "gpt-4o", 503, "service unavailable");
        assertEquals(450L, registry.cooldownRemainingSec("openai", "gpt-4o"));

        // 4th -> 900s (capped)
        registry.recordFailure("openai", "gpt-4o", 503, "service unavailable");
        assertEquals(900L, registry.cooldownRemainingSec("openai", "gpt-4o"));
        registry.recordFailure("openai", "gpt-4o", 503, "service unavailable");
        assertEquals(900L, registry.cooldownRemainingSec("openai", "gpt-4o"));

        // Advance past cooldown
        clock.advanceSec(901L);
        assertTrue(registry.isAvailable("openai", "gpt-4o"));

        // Trip again then reset via success
        registry.recordFailure("anthropic", "claude-sonnet-4", 429, "rate_limit");
        assertFalse(registry.isAvailable("anthropic", "claude-sonnet-4"));
        registry.recordSuccess("anthropic", "claude-sonnet-4");
        assertTrue(registry.isAvailable("anthropic", "claude-sonnet-4"));

        // Manual reset clears entries
        List<LlmHealthEntry> snap = registry.snapshot();
        assertFalse(snap.isEmpty());
        registry.reset("openai", null);
        assertTrue(registry.snapshot().stream().noneMatch(e -> "openai".equals(e.providerCode())));
    }
}
