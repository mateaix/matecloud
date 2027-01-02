package vip.mate.api.authz.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * Flat Fastjson2-compatible response for single ReBAC Check.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckResponse implements Serializable {
    private static final long serialVersionUID = 1L;

    private boolean allowed;
    private Long validUntilEpochMs;
    private long resolvedRevision;
    private String cacheTier;
    private List<String> trace;
}
