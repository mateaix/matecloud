package vip.mate.starter.rebac.datascope;

import org.junit.jupiter.api.Test;
import vip.mate.api.authz.dto.BatchCheckRequest;
import vip.mate.api.authz.dto.BatchCheckResponse;
import vip.mate.base.authz.ConsistencyLevel;
import vip.mate.base.authz.SubjectRef;
import vip.mate.starter.rebac.client.RebacClientPort;
import vip.mate.starter.rebac.config.RebacProperties;
import vip.mate.starter.rebac.core.RebacTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RebacPageFetcherTest {

    @Test
    void streamsBatchesUntilPageSizeIsFilled() {
        RebacClientPort client = mock(RebacClientPort.class);
        when(client.batchCheck(any(BatchCheckRequest.class))).thenAnswer(inv -> {
            BatchCheckRequest req = inv.getArgument(0);
            Map<String, Boolean> out = new LinkedHashMap<>();
            for (var item : req.getItems()) {
                int num = Integer.parseInt(item.getObjectId().substring(1));
                out.put(item.getKey(), num % 2 == 0);
            }
            return BatchCheckResponse.builder().results(out).build();
        });

        List<String> all = List.of("p1", "p2", "p3", "p4", "p5", "p6", "p7", "p8");
        RebacPageFetcher fetcher = new RebacPageFetcher(new RebacTemplate(client, new RebacProperties()));
        List<String> page = fetcher.fetchPage(
                "t1", "project", "can_read", SubjectRef.of("user", "u1"),
                3, 5, ConsistencyLevel.MINIMIZE_LATENCY, null,
                id -> id,
                (offset, limit) -> offset >= all.size() ? List.of() : all.subList(offset, Math.min(all.size(), offset + limit)));

        assertThat(page).containsExactly("p2", "p4", "p6");
    }
}
