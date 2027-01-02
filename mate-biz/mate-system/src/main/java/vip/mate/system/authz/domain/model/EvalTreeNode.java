package vip.mate.system.authz.domain.model;

import java.util.List;

/**
 * Pure domain representation of an Expand userset tree.
 */
public record EvalTreeNode(
        String nodeType,
        String objectRef,
        String relation,
        List<String> subjects,
        List<EvalTreeNode> children
) {
    public EvalTreeNode {
        subjects = subjects == null ? List.of() : List.copyOf(subjects);
        children = children == null ? List.of() : List.copyOf(children);
    }
}
