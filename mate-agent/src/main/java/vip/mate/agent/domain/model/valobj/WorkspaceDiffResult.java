package vip.mate.agent.domain.model.valobj;

import java.util.List;

public record WorkspaceDiffResult(
        String branchName,
        String baseRef,
        int filesChanged,
        int insertions,
        int deletions,
        String unifiedDiff,
        List<String> changedFiles
) {
}
