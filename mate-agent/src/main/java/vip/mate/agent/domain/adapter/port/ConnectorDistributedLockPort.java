package vip.mate.agent.domain.adapter.port;

import java.util.function.Supplier;

/**
 * Single-flight distributed lock port used for MCP discovery probes and OAuth token refreshes.
 */
public interface ConnectorDistributedLockPort {
    <T> T executeWithLock(String lockKey, long waitSeconds, Supplier<T> action);
}
