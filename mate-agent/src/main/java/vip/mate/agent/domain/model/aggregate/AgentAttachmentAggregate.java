package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.AttachmentStatus;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentAttachmentAggregate {
    private String id;
    private String tenantId;
    private String taskId;
    private String originalName;
    private String safeName;
    private String mimeType;
    private Long sizeBytes;
    private String sha256Hex;
    private String storagePath;
    private AttachmentStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
