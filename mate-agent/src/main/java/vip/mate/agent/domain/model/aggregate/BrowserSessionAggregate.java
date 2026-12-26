package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.BrowserSessionStatus;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BrowserSessionAggregate {
    private String id;
    private String tenantId;
    private String taskId;
    private String title;
    private String startUrl;
    private String cdpEndpoint;
    private BrowserSessionStatus status;
    private String viewport;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public void startRecording() {
        this.status = BrowserSessionStatus.RECORDING;
    }

    public void stopRecording() {
        this.status = BrowserSessionStatus.STOPPED;
    }
}
