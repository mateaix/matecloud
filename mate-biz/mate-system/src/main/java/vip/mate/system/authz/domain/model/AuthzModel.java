package vip.mate.system.authz.domain.model;

import vip.mate.system.authz.domain.dsl.AuthzSchema;

public record AuthzModel(
        String id,
        String tenantId,
        String modelVersion,
        String dslText,
        AuthzSchema schema,
        String status
) {
}
