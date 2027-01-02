package vip.mate.system.authz.domain.model;

import java.time.Instant;
import java.util.List;

/**
 * Pure domain result of a Check evaluation, carrying {@code validUntil} so the
 * cache layer can clamp TTL for time-bound conditions (RFC-065 §5.5 / §6.2).
 */
public record CheckEvalResult(
        boolean allowed,
        Instant validUntil,
        List<String> trace,
        int maxDepthReached,
        int nodesVisited
) {
    public CheckEvalResult {
        trace = trace == null ? List.of() : List.copyOf(trace);
    }

    public static CheckEvalResult allow(Instant validUntil, List<String> trace, int depth, int nodes) {
        return new CheckEvalResult(true, validUntil, trace, depth, nodes);
    }

    public static CheckEvalResult deny(Instant validUntil, List<String> trace, int depth, int nodes) {
        return new CheckEvalResult(false, validUntil, trace, depth, nodes);
    }
}
