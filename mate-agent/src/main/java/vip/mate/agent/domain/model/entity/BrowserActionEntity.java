package vip.mate.agent.domain.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.BrowserActionType;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BrowserActionEntity {
    private String id;
    private String sessionId;
    private Integer seqNo;
    private BrowserActionType actionType;
    private String selector;
    private String targetUrl;
    private String inputValueMasked;
    private String note;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
