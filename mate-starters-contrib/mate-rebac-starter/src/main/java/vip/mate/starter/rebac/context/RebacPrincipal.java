package vip.mate.starter.rebac.context;

import vip.mate.base.authz.SubjectRef;

import java.util.Objects;

/**
 * Explicit caller identity for ReBAC checks (tenant + subject).
 */
public record RebacPrincipal(String tenantId, SubjectRef subject) {
    public RebacPrincipal {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(subject, "subject must not be null");
    }
}
