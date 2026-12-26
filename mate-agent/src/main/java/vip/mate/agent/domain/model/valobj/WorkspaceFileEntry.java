package vip.mate.agent.domain.model.valobj;

public record WorkspaceFileEntry(
        String path,
        boolean directory,
        long sizeBytes,
        String gitStatus
) {
}
