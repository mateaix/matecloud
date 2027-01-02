package vip.mate.system.authz.domain.model;

public record EvalOptions(
        int maxDepth,
        int maxNodesVisited,
        int maxTuplesScanned,
        boolean debugTrace
) {
    public static EvalOptions defaults() {
        return new EvalOptions(15, 200, 5000, false);
    }

    public EvalOptions withDebugTrace(boolean debugTrace) {
        return new EvalOptions(maxDepth, maxNodesVisited, maxTuplesScanned, debugTrace);
    }
}
