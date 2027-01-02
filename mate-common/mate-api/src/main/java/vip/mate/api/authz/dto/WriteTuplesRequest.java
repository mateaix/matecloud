package vip.mate.api.authz.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WriteTuplesRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private String tenantId;
    private List<TupleDTO> writes;
    private List<TupleDTO> deletes;
    private String operatorId;
    private String traceId;
}
