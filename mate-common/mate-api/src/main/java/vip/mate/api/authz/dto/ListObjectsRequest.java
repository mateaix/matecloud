package vip.mate.api.authz.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.base.authz.ConsistencyLevel;

import java.io.Serializable;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ListObjectsRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private String tenantId;
    private String objectType;
    private String relation;
    private String subjectType;
    private String subjectId;
    private String subjectRelation;
    private ConsistencyLevel consistency;
    private String zookie;
    private Integer limit;
    private Map<String, Object> context;
}
