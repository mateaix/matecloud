package vip.mate.api.authz.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * Flat tree node DTO (explicit {@code nodeType} avoids polymorphic Fastjson2 issues).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UsersetTreeNode implements Serializable {
    private static final long serialVersionUID = 1L;

    private String nodeType;
    private String objectRef;
    private String relation;
    private List<String> subjects;
    private List<UsersetTreeNode> children;
}
