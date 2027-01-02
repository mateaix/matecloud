package vip.mate.starter.rebac.client;

import com.alibaba.fastjson2.JSON;
import org.junit.jupiter.api.Test;
import vip.mate.api.authz.dto.BatchCheckItem;
import vip.mate.api.authz.dto.BatchCheckRequest;
import vip.mate.api.authz.dto.BatchCheckResponse;
import vip.mate.api.authz.dto.CheckRequest;
import vip.mate.api.authz.dto.CheckResponse;
import vip.mate.api.authz.dto.ExpandRequest;
import vip.mate.api.authz.dto.ExpandResponse;
import vip.mate.api.authz.dto.ListObjectsRequest;
import vip.mate.api.authz.dto.ListObjectsResponse;
import vip.mate.api.authz.dto.TupleDTO;
import vip.mate.api.authz.dto.UsersetTreeNode;
import vip.mate.api.authz.dto.WriteTuplesRequest;
import vip.mate.api.authz.dto.WriteTuplesResponse;
import vip.mate.base.authz.ConsistencyLevel;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies every RPC DTO in {@code mate-api} round-trips cleanly through Fastjson2
 * (Dubbo Triple's default serialization in {@code mate-defaults.yml}, RFC-065 P1-5).
 */
class RebacDtoFastjson2Test {

    @Test
    void checkAndWriteDtosRoundTrip() {
        CheckRequest req = CheckRequest.builder()
                .tenantId("t1").objectType("project").objectId("p1").relation("can_read")
                .subjectType("user").subjectId("u1").subjectRelation("")
                .consistency(ConsistencyLevel.AT_LEAST_AS_FRESH).zookie("zk-1")
                .context(Map.of("clientIp", "10.0.0.1")).debugTrace(true).build();
        CheckRequest decodedReq = JSON.parseObject(JSON.toJSONString(req), CheckRequest.class);
        assertThat(decodedReq).isEqualTo(req);

        CheckResponse resp = CheckResponse.builder()
                .allowed(true).validUntilEpochMs(123456L).resolvedRevision(9L)
                .cacheTier("L1").trace(List.of("DIRECT_HIT")).build();
        assertThat(JSON.parseObject(JSON.toJSONString(resp), CheckResponse.class)).isEqualTo(resp);

        WriteTuplesRequest wreq = WriteTuplesRequest.builder()
                .tenantId("t1").operatorId("admin").traceId("tr-1")
                .writes(List.of(TupleDTO.builder()
                        .objectType("project").objectId("p1").relation("viewer")
                        .subjectType("dept").subjectId("10").subjectRelation("member")
                        .conditionName("not_expired").conditionContext(Map.of("expires_at", "2030-01-01T00:00:00Z"))
                        .build()))
                .deletes(List.of()).build();
        assertThat(JSON.parseObject(JSON.toJSONString(wreq), WriteTuplesRequest.class)).isEqualTo(wreq);

        WriteTuplesResponse wresp = WriteTuplesResponse.builder().revision(12L).zookie("zk-12").build();
        assertThat(JSON.parseObject(JSON.toJSONString(wresp), WriteTuplesResponse.class)).isEqualTo(wresp);
    }

    @Test
    void batchListAndExpandDtosRoundTrip() {
        BatchCheckRequest breq = BatchCheckRequest.builder()
                .tenantId("t1").consistency(ConsistencyLevel.MINIMIZE_LATENCY)
                .items(List.of(BatchCheckItem.builder().key("k1").objectType("project").objectId("p1")
                        .relation("can_read").subjectType("user").subjectId("u1").build()))
                .build();
        assertThat(JSON.parseObject(JSON.toJSONString(breq), BatchCheckRequest.class)).isEqualTo(breq);

        BatchCheckResponse bresp = BatchCheckResponse.builder().results(Map.of("k1", true)).resolvedRevision(3L).build();
        assertThat(JSON.parseObject(JSON.toJSONString(bresp), BatchCheckResponse.class)).isEqualTo(bresp);

        ListObjectsRequest lreq = ListObjectsRequest.builder()
                .tenantId("t1").objectType("project").relation("can_read")
                .subjectType("user").subjectId("u1").limit(100).build();
        assertThat(JSON.parseObject(JSON.toJSONString(lreq), ListObjectsRequest.class)).isEqualTo(lreq);

        ListObjectsResponse lresp = ListObjectsResponse.builder()
                .objectIds(List.of("p1", "p2")).truncated(false).resolvedRevision(5L).build();
        assertThat(JSON.parseObject(JSON.toJSONString(lresp), ListObjectsResponse.class)).isEqualTo(lresp);

        ExpandRequest ereq = ExpandRequest.builder()
                .tenantId("t1").objectType("project").objectId("p1").relation("can_read").build();
        assertThat(JSON.parseObject(JSON.toJSONString(ereq), ExpandRequest.class)).isEqualTo(ereq);

        UsersetTreeNode child = UsersetTreeNode.builder()
                .nodeType("DIRECT").objectRef("project:p1").relation("viewer")
                .subjects(List.of("user:u1")).children(List.of()).build();
        ExpandResponse eresp = ExpandResponse.builder()
                .root(UsersetTreeNode.builder()
                        .nodeType("UNION").objectRef("project:p1").relation("can_read")
                        .subjects(List.of()).children(List.of(child)).build())
                .resolvedRevision(7L).build();
        assertThat(JSON.parseObject(JSON.toJSONString(eresp), ExpandResponse.class)).isEqualTo(eresp);
    }
}
