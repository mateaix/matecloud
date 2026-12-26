package vip.mate.agent.domain.model.valobj;

public record SandboxCommandResult(
        String command,
        int exitCode,
        String stdout,
        String stderr,
        long durationMs,
        boolean timedOut
) {
}
