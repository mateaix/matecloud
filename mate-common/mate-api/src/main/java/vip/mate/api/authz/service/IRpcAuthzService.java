/*
 * Copyright (c) 2024-2026 Beijing Daotiandi Technology Co., Ltd.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package vip.mate.api.authz.service;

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
import vip.mate.base.result.Result;

/**
 * Dubbo RPC contract for the built-in ReBAC (Zanzibar-style) authorization engine.
 *
 * <p><b>Security constraint (RFC-065 §9.2):</b> methods MUST NOT carry
 * {@code @CrossTenantRpc}. Every call runs inside an authenticated tenant context,
 * and the provider explicitly validates {@code tenantId} on every entry point.
 *
 * @author mateaix
 */
public interface IRpcAuthzService {

    Result<CheckResponse> check(CheckRequest request);

    Result<BatchCheckResponse> batchCheck(BatchCheckRequest request);

    Result<WriteTuplesResponse> writeTuples(WriteTuplesRequest request);

    Result<ListObjectsResponse> listObjects(ListObjectsRequest request);

    Result<ExpandResponse> expand(ExpandRequest request);
}
