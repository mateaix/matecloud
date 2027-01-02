package vip.mate.starter.rebac.client;

import lombok.RequiredArgsConstructor;
import vip.mate.api.authz.dto.BatchCheckRequest;
import vip.mate.api.authz.dto.BatchCheckResponse;
import vip.mate.api.authz.dto.CheckRequest;
import vip.mate.api.authz.dto.CheckResponse;
import vip.mate.api.authz.dto.ExpandRequest;
import vip.mate.api.authz.dto.ExpandResponse;
import vip.mate.api.authz.dto.ListObjectsRequest;
import vip.mate.api.authz.dto.ListObjectsResponse;
import vip.mate.api.authz.dto.WriteTuplesRequest;
import vip.mate.api.authz.dto.WriteTuplesResponse;
import vip.mate.api.authz.service.IRpcAuthzService;

/**
 * In-process adapter for monolith mode ({@code mate.rpc.mode=local}).
 */
@RequiredArgsConstructor
public class LocalRebacClientAdapter implements RebacClientPort {

    private final IRpcAuthzService localAuthzService;

    @Override
    public CheckResponse check(CheckRequest request) {
        return DubboRebacClientAdapter.unwrap(() -> localAuthzService.check(request), "check");
    }

    @Override
    public BatchCheckResponse batchCheck(BatchCheckRequest request) {
        return DubboRebacClientAdapter.unwrap(() -> localAuthzService.batchCheck(request), "batchCheck");
    }

    @Override
    public WriteTuplesResponse writeTuples(WriteTuplesRequest request) {
        return DubboRebacClientAdapter.unwrap(() -> localAuthzService.writeTuples(request), "writeTuples");
    }

    @Override
    public ListObjectsResponse listObjects(ListObjectsRequest request) {
        return DubboRebacClientAdapter.unwrap(() -> localAuthzService.listObjects(request), "listObjects");
    }

    @Override
    public ExpandResponse expand(ExpandRequest request) {
        return DubboRebacClientAdapter.unwrap(() -> localAuthzService.expand(request), "expand");
    }
}
