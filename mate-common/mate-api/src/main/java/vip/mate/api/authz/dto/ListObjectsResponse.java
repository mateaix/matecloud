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
public class ListObjectsResponse implements Serializable {
    private static final long serialVersionUID = 1L;

    private List<String> objectIds;
    private boolean truncated;
    private long resolvedRevision;
}
