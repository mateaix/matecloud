package vip.mate.starter.rebac.datascope;

import lombok.RequiredArgsConstructor;
import vip.mate.api.authz.dto.BatchCheckItem;
import vip.mate.api.authz.dto.BatchCheckResponse;
import vip.mate.base.authz.ConsistencyLevel;
import vip.mate.base.authz.SubjectRef;
import vip.mate.starter.rebac.core.RebacTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Strategy B helper for large/truncated {@code listObjects} results (RFC-065 §7.3):
 * streams candidate batches and filters them with {@code batchCheck} until {@code pageSize} is filled.
 */
@RequiredArgsConstructor
public class RebacPageFetcher {

    private final RebacTemplate rebacTemplate;

    public <T> List<T> fetchPage(String tenantId,
                                 String objectType,
                                 String relation,
                                 SubjectRef subject,
                                 int pageSize,
                                 int maxBatches,
                                 ConsistencyLevel consistency,
                                 String zookie,
                                 Function<T, String> idExtractor,
                                 BiFunction<Integer, Integer, List<T>> batchLoader) {
        if (pageSize <= 0) {
            return List.of();
        }
        int batchSize = Math.max(pageSize * 2, 20);
        int offset = 0;
        List<T> accepted = new ArrayList<>(pageSize);

        for (int batchIdx = 0; batchIdx < maxBatches && accepted.size() < pageSize; batchIdx++) {
            List<T> candidates = batchLoader.apply(offset, batchSize);
            if (candidates == null || candidates.isEmpty()) {
                break;
            }
            List<BatchCheckItem> items = new ArrayList<>(candidates.size());
            for (int i = 0; i < candidates.size(); i++) {
                items.add(BatchCheckItem.builder()
                        .key(Integer.toString(i))
                        .objectType(objectType)
                        .objectId(idExtractor.apply(candidates.get(i)))
                        .relation(relation)
                        .subjectType(subject.type())
                        .subjectId(subject.id())
                        .subjectRelation(subject.relation())
                        .build());
            }
            BatchCheckResponse resp = rebacTemplate.batchCheck(tenantId, items, consistency, zookie);
            Map<String, Boolean> map = (resp == null || resp.getResults() == null) ? Map.of() : resp.getResults();
            for (int i = 0; i < candidates.size() && accepted.size() < pageSize; i++) {
                if (Boolean.TRUE.equals(map.get(Integer.toString(i)))) {
                    accepted.add(candidates.get(i));
                }
            }
            offset += candidates.size();
            if (candidates.size() < batchSize) {
                break;
            }
        }
        return accepted;
    }
}
