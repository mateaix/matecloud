package vip.mate.api.authz.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.base.authz.ConsistencyLevel;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExpandRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private String tenantId;
    private String objectType;
    private String objectId;
    private String relation;
    private ConsistencyLevel consistency;
    private String zookie;
}
