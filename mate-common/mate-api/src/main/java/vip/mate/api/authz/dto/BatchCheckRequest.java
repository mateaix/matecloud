package vip.mate.api.authz.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.base.authz.ConsistencyLevel;

import java.io.Serializable;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchCheckRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private String tenantId;
    private ConsistencyLevel consistency;
    private String zookie;
    private List<BatchCheckItem> items;
}
