package vip.mate.starter.rebac.client;

import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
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
import vip.mate.api.rpc.RpcConstants;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.result.Result;

import java.util.function.Supplier;

/**
 * Fail-closed Dubbo client adapter for microservice mode ({@code mate.rpc.mode=dubbo}).
 */
@Slf4j
public class DubboRebacClientAdapter implements RebacClientPort {

    @DubboReference(version = RpcConstants.VERSION, group = RpcConstants.GROUP_AUTHZ, check = false)
    private IRpcAuthzService rpcAuthzService;

    @Override
    public CheckResponse check(CheckRequest request) {
        return unwrap(() -> rpcAuthzService.check(request), "check");
    }

    @Override
    public BatchCheckResponse batchCheck(BatchCheckRequest request) {
        return unwrap(() -> rpcAuthzService.batchCheck(request), "batchCheck");
    }

    @Override
    public WriteTuplesResponse writeTuples(WriteTuplesRequest request) {
        return unwrap(() -> rpcAuthzService.writeTuples(request), "writeTuples");
    }

    @Override
    public ListObjectsResponse listObjects(ListObjectsRequest request) {
        return unwrap(() -> rpcAuthzService.listObjects(request), "listObjects");
    }

    @Override
    public ExpandResponse expand(ExpandRequest request) {
        return unwrap(() -> rpcAuthzService.expand(request), "expand");
    }

    public static <T> T unwrap(Supplier<Result<T>> call, String op) {
        try {
            Result<T> res = call.get();
            if (res == null) {
                throw new BizException(AuthzErrorCode.AUTHZ_RPC_UNAVAILABLE.getCode(),
                        "Null response from authz service on " + op);
            }
            if (!Boolean.TRUE.equals(res.getSuccess())) {
                throw new BizException(res.getCode(), res.getMsg());
            }
            return res.getData();
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("[rebac] Authz RPC '{}' failed (fail-closed): {}", op, e.getMessage());
            throw new BizException(AuthzErrorCode.AUTHZ_RPC_UNAVAILABLE.getCode(),
                    "Authorization service unavailable during " + op);
        }
    }
}
