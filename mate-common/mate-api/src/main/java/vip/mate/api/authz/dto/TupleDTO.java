package vip.mate.api.authz.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Map;

/**
 * Flat Fastjson2-compatible DTO for a single ReBAC relation tuple.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TupleDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private String objectType;
    private String objectId;
    private String relation;
    private String subjectType;
    private String subjectId;
    private String subjectRelation;
    private String conditionName;
    private Map<String, Object> conditionContext;
}
