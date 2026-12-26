package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.TerminalSessionStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TerminalSessionAggregate {
    private String id;
    private String tenantId;
    private String workspaceId;
    private String title;
    private String shellKind;
    private TerminalSessionStatus status;
    private String historyJson;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public void close() {
        this.status = TerminalSessionStatus.CLOSED;
    }

    public void ensureOpen() {
        if (this.status != TerminalSessionStatus.OPEN) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Terminal session is already closed");
        }
    }
}
