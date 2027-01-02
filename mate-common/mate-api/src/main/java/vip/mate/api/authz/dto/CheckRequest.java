package vip.mate.api.authz.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.base.authz.ConsistencyLevel;

import java.io.Serializable;
import java.util.Map;

/**
 * Flat Fastjson2-compatible request for single ReBAC Check.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private String tenantId;
    private String objectType;
    private String objectId;
    private String relation;
    private String subjectType;
    private String subjectId;
    private String subjectRelation;
    private ConsistencyLevel consistency;
    private String zookie;
    private Map<String, Object> context;
    private boolean debugTrace;
}
