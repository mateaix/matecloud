package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.ThemeMode;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConsoleThemeAggregate {
    private String id;
    private String tenantId;
    private String themeCode;
    private String name;
    private ThemeMode mode;
    private String tokensJson;
    private Integer active;
    private Integer builtin;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public boolean isBuiltin() {
        return Integer.valueOf(1).equals(this.builtin);
    }

    public boolean isActive() {
        return Integer.valueOf(1).equals(this.active);
    }
}
