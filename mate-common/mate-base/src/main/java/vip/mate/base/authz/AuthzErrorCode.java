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
package vip.mate.base.authz;

import lombok.AllArgsConstructor;
import lombok.Getter;
import vip.mate.base.exception.ErrorCode;

/**
 * Error codes for the built-in ReBAC (Zanzibar-style) authorization engine (RFC-065).
 *
 * @author mateaix
 */
@Getter
@AllArgsConstructor
public enum AuthzErrorCode implements ErrorCode {

    INVALID_ARGUMENT("SECA101", "Invalid authorization object, subject, or tenant identifier"),
    INVALID_DSL("SECA102", "Authorization DSL syntax or validation error"),
    INVALID_ZOOKIE("SECA103", "Invalid, expired, cross-tenant, or forged zookie token"),
    MODEL_INCOMPATIBLE("SECA104", "Model change removes types or relations with existing tuples"),
    ACCESS_DENIED("SECB101", "ReBAC authorization denied"),
    ACTIVE_MODEL_NOT_FOUND("SECB102", "No active authorization model found for tenant"),
    EVAL_LIMIT_EXCEEDED("SECB103", "Authorization graph evaluation exceeded depth or node limit"),
    AUTHZ_RPC_UNAVAILABLE("SECC101", "Authorization service unavailable (fail-closed)");

    private final String code;
    private final String message;
}
