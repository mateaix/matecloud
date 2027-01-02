package vip.mate.starter.rebac.client;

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

/**
 * Dual-mode transport port (Dubbo in microservice mode, in-process in monolith mode).
 */
public interface RebacClientPort {

    CheckResponse check(CheckRequest request);

    BatchCheckResponse batchCheck(BatchCheckRequest request);

    WriteTuplesResponse writeTuples(WriteTuplesRequest request);

    ListObjectsResponse listObjects(ListObjectsRequest request);

    ExpandResponse expand(ExpandRequest request);
}
