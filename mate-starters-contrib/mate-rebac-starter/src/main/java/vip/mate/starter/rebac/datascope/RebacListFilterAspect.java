package vip.mate.starter.rebac.datascope;

import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import vip.mate.api.authz.dto.ListObjectsResponse;
import vip.mate.starter.rebac.context.RebacPrincipal;
import vip.mate.starter.rebac.context.RebacSubjectResolver;
import vip.mate.starter.rebac.core.RebacTemplate;

import java.util.List;

/**
 * Resolves accessible object ids via {@code listObjects} and binds {@link RebacListFilterHolder}
 * for the duration of the annotated method.
 */
@Aspect
@RequiredArgsConstructor
public class RebacListFilterAspect {

    private final RebacTemplate rebacTemplate;
    private final RebacSubjectResolver subjectResolver;

    @Around("@annotation(filter)")
    public Object around(ProceedingJoinPoint pjp, RebacListFilter filter) throws Throwable {
        RebacPrincipal principal = subjectResolver.resolveCurrentPrincipal();
        String zookie = subjectResolver.resolveCurrentZookie();
        ListObjectsResponse resp = rebacTemplate.listObjectIds(
                principal.tenantId(), filter.objectType(), filter.relation(),
                principal.subject(), null, zookie);

        List<String> ids = (resp == null || resp.getObjectIds() == null) ? List.of() : resp.getObjectIds();
        boolean truncated = resp != null && resp.isTruncated();

        RebacListFilterContext prev = RebacListFilterHolder.get();
        RebacListFilterHolder.set(new RebacListFilterContext(
                filter.idColumn(), filter.includeTables(), ids, truncated));
        try {
            return pjp.proceed();
        } finally {
            if (prev == null) {
                RebacListFilterHolder.clear();
            } else {
                RebacListFilterHolder.set(prev);
            }
        }
    }
}
